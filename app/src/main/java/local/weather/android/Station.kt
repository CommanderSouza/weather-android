package local.weather.android

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import local.escale.integration.EscaleProvider
import local.weather.core.AlertReport
import local.weather.core.Astro
import local.weather.core.BadAnswerException
import local.weather.core.Forecast
import local.weather.core.MetNorway
import local.weather.core.OpenMeteo
import local.weather.core.Place
import local.weather.core.Settings
import local.weather.core.Source
import local.weather.core.Units
import local.weather.core.Warnings
import local.weather.core.Weather
import local.weather.core.json
import java.io.File
import java.io.IOException
import java.time.ZoneId
import java.util.Locale

/** What a place is asked for, each from a site of its own. */
enum class Part { Position, Forecast, Air, Warnings }

/** Why something did not come. */
enum class Trouble { NoPermission, LocationOff, NotFound, Offline, Busy, Refused, Unreadable }

data class State(
    val settings: Settings = Settings(),
    /** By the place's id. */
    val weathers: Map<String, Weather> = emptyMap(),
    /** The places that are being asked for. */
    val asking: Set<String> = emptySet(),
    val troubles: Map<String, Map<Part, Trouble>> = emptyMap(),
    /** The files were read. */
    val loaded: Boolean = false,
) {
    val places get() = settings.places
    val units get() = settings.units ?: Units.of(Locale.getDefault().country)
    fun weather(place: Place) = weathers[place.id]
}

/** Where a place's clocks are, or the phone's while that is not known. */
val Place.clock: ZoneId get() = zone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

fun now() = System.currentTimeMillis() / 1000

/** The whole app: the places, their weather, and everything that changes them. */
object Station {
    private lateinit var app: Context
    internal lateinit var http: Web
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val writing = Mutex()
    private val jobs = HashMap<String, Job>()

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    /** Whether somebody looks at the app. */
    @Volatile var open = false

    /** Forecasts change by the hour and warnings any time; the air is counted twice a day. */
    private const val FRESH = 20 * 60L
    private const val AIR_FRESH = 3 * 3600L

    /** Even a pull on the list does not ask a site more often than this. */
    private const val AGAIN = 60L

    @Synchronized
    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        http = Http(app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "0")
        scope.launch {
            val settings = read("settings", Settings.serializer()) ?: Settings()
            val weathers = read("weather", MapSerializer(String.serializer(), Weather.serializer())).orEmpty()
            _state.update { State(settings, weathers.filterKeys { id -> settings.places.any { it.id == id } }, loaded = true) }
            LookJob.keep(app, settings)
            DayNews.plan(app, settings)
        }
    }

    suspend fun ready(): State = state.first { it.loaded }

    /** Changes what the user chose. The work in the background follows. */
    fun change(block: (Settings) -> Settings) {
        val before = _state.value.settings
        _state.update { it.copy(settings = block(it.settings)) }
        val after = _state.value.settings
        if (after == before) return
        scope.launch {
            save()
            if (after.hours != before.hours) LookJob.plan(app, after)
            if (after.today != before.today || after.tomorrow != before.tomorrow) DayNews.plan(app, after)
        }
        if (after.places.firstOrNull() != before.places.firstOrNull()) EscaleProvider.changed(app)
        // Another source, or something that was not asked for until now
        if (after.source != before.source || after.air != before.air || after.warnings != before.warnings || after.places.any { place -> before.places.none { it.id == place.id && it.source == place.source } }) lookAll()
    }

    /** Adds a place, or finds it when it is there. The place of the phone always comes first when it is new. */
    fun add(place: Place) = change { settings ->
        if (settings.places.any { it.id == place.id }) settings else settings.copy(places = if (place.here) listOf(place) + settings.places else settings.places + place)
    }

    fun remove(place: Place) {
        change { it.copy(places = it.places.filter { other -> other.id != place.id }) }
        _state.update { it.copy(weathers = it.weathers - place.id, troubles = it.troubles - place.id) }
        scope.launch { save() }
    }

    /** Asks for what is old at every place. */
    fun lookAll() {
        for (place in _state.value.places) look(place.id)
    }

    /** Asks for what is old at a place, or for everything if [now]. One that is already being asked for goes on. */
    fun look(id: String, now: Boolean = false): Job = synchronized(jobs) {
        jobs[id]?.takeIf { it.isActive }?.let { running ->
            // The settings may have changed since it began, so look again after it
            return@synchronized if (now) running else scope.launch { running.join(); fetch(id, false) }
        }
        scope.launch { fetch(id, now) }.also { jobs[id] = it }
    }

    /** The same for the first place, for the work in the background, which has to wait for the end. */
    suspend fun lookAtFirst(): Pair<Place, Weather>? {
        val id = ready().places.firstOrNull()?.id ?: return null
        look(id).join()
        val state = _state.value
        val place = state.places.firstOrNull { it.id == id } ?: return null
        return state.weather(place)?.let { place to it }
    }

    private suspend fun fetch(id: String, force: Boolean) {
        ready()
        _state.update { it.copy(asking = it.asking + id) }
        try {
            val troubles = HashMap<Part, Trouble>()
            var place = _state.value.places.firstOrNull { it.id == id } ?: return
            if (place.here) {
                val (found, trouble) = follow(place)
                place = found
                if (trouble != null) troubles[Part.Position] = trouble
                if (!place.known) return _state.update { it.copy(troubles = it.troubles + (id to troubles)) }
            }
            val settings = _state.value.settings
            val before = _state.value.weathers[id]
            val old = before?.takeIf { Warnings.near(it.lat, it.lon, place.lat, place.lon) } ?: Weather(place.lat, place.lon)
            val source = settings.sourceOf(place)
            val time = now()
            // A clock that was set back makes everything look new for ever
            fun old(taken: Long?, fresh: Long) = taken == null || taken > time || time - taken > if (force) minOf(AGAIN, fresh) else fresh
            val new = coroutineScope {
                val forecast = async { if (old.forecast?.source != source || old(old.forecast.taken, FRESH)) part(Part.Forecast, troubles) { forecast(source, place, time) } else null }
                val air = async { if (settings.air && old(old.air?.taken, AIR_FRESH)) part(Part.Air, troubles) { OpenMeteo.air(http.get(OpenMeteo.airUrl(place.lat, place.lon)), time) } else null }
                val warnings = async { if (settings.warnings && old(old.alerts?.taken, FRESH)) part(Part.Warnings, troubles) { warnings(place, time) } else null }
                Weather(
                    place.lat, place.lon, forecast.await() ?: old.forecast, if (settings.air) air.await() ?: old.air else null,
                    if (settings.warnings) warnings.await() ?: old.alerts else null,
                )
            }
            val zone = new.forecast?.zone ?: new.air?.zone
            _state.update { state ->
                // It may have been removed meanwhile
                if (state.places.none { it.id == id }) return@update state
                state.copy(
                    weathers = state.weathers + (id to new), troubles = state.troubles + (id to troubles.toMap()),
                    settings = if (zone == null) state.settings else state.settings.copy(places = state.places.map { if (it.id == id) it.copy(zone = zone) else it }),
                )
            }
            save()
            // Escale asks again when it hears this, and that ends up here: only news may be told, or it goes round for ever.
            if (new != before && _state.value.places.firstOrNull()?.id == id) EscaleProvider.changed(app)
        } finally {
            _state.update { it.copy(asking = it.asking - id) }
        }
    }

    /** Finds out where the phone is now. The last place stays if that does not work. */
    private suspend fun follow(place: Place): Pair<Place, Trouble?> {
        if (Here.access(app) == Here.Access.None) return place to Trouble.NoPermission
        // In the background Android tells the position only with a permission of its own; without it the last place has to do.
        if (!open && place.known && Here.access(app) != Here.Access.Always) return place to null
        if (!Here.isOn(app)) return place to Trouble.LocationOff
        val found = Here.find(app) ?: return place to Trouble.NotFound
        val moved = !place.known || Warnings.distance(place.lat, place.lon, found.latitude, found.longitude) > 1.5
        if (!moved && place.name.isNotEmpty()) return place to null
        val name = Here.name(app, http, found.latitude, found.longitude, _state.value.settings.names)
        val far = !place.known || !Warnings.near(place.lat, place.lon, found.latitude, found.longitude)
        val new = place.copy(
            lat = found.latitude, lon = found.longitude, name = name?.first ?: if (far) "" else place.name, region = name?.second ?: if (far) "" else place.region,
            zone = if (far) null else place.zone,
        )
        _state.update { it.copy(settings = it.settings.copy(places = it.places.map { other -> if (other.id == place.id) new.copy(source = other.source) else other })) }
        return new to null
    }

    private suspend fun forecast(source: Source, place: Place, time: Long): Forecast = when (source) {
        Source.OpenMeteo -> OpenMeteo.forecast(http.get(OpenMeteo.forecastUrl(place.lat, place.lon)), time)
        Source.MetNorway -> MetNorway.forecast(http.get(MetNorway.forecastUrl(place.lat, place.lon)), time) { Astro.light(place.lat, place.lon, it) }
    }

    private suspend fun warnings(place: Place, time: Long): AlertReport {
        val ids = Warnings.ids(http.get(Warnings.listUrl(place.lat, place.lon))).take(30)
        val language = Locale.getDefault().toLanguageTag()
        val alerts = coroutineScope {
            ids.map { id ->
                async {
                    val cap = http.get(Warnings.alertUrl(id))
                    try {
                        Warnings.read(cap, id, place.lat, place.lon, language)
                    } catch (e: BadAnswerException) {
                        Log.w("Weather", "Warning $id cannot be read", e) // the others still can
                        null
                    }
                }
            }.awaitAll()
        }
        return AlertReport(time, Warnings.merge(alerts.filterNotNull()))
    }

    private suspend fun <T> part(part: Part, troubles: MutableMap<Part, Trouble>, block: suspend () -> T): T? = try {
        withContext(Dispatchers.Default) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Log.w("Weather", "$part did not come: ${e.message}")
        synchronized(troubles) { troubles[part] = trouble(e) }
        null
    }

    internal fun trouble(e: IOException) = when (e) {
        is BadAnswerException -> Trouble.Unreadable
        is RefusedException -> if (e.code == 429 || e.code >= 500) Trouble.Busy else Trouble.Refused
        else -> Trouble.Offline
    }

    suspend fun search(query: String): List<Place> = OpenMeteo.places(http.get(OpenMeteo.searchUrl(query, Locale.getDefault().language)))

    private suspend fun save() = writing.withLock {
        val state = _state.value
        withContext(Dispatchers.IO) {
            write("settings", json.encodeToString(Settings.serializer(), state.settings))
            write("weather", json.encodeToString(MapSerializer(String.serializer(), Weather.serializer()), state.weathers))
        }
    }

    private fun file(name: String) = AtomicFile(File(app.filesDir, "$name.json"))

    private fun write(name: String, text: String) {
        val file = file(name)
        val stream = try {
            file.startWrite()
        } catch (e: IOException) {
            Log.w("Weather", "$name was not kept", e)
            return
        }
        try {
            stream.write(text.toByteArray())
            file.finishWrite(stream)
        } catch (e: IOException) {
            file.failWrite(stream)
            Log.w("Weather", "$name was not kept", e)
        }
    }

    private suspend fun <T> read(name: String, serializer: KSerializer<T>): T? = withContext(Dispatchers.IO) {
        try {
            json.decodeFromString(serializer, file(name).readFully().decodeToString())
        } catch (e: IOException) {
            null // the first start
        } catch (e: SerializationException) {
            Log.w("Weather", "$name cannot be read", e)
            null
        }
    }
}
