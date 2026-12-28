package local.weather.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Keeps what it does not know out, so an older or newer version can read what another one wrote. */
val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }

/** A place with a forecast. [here] is the one that follows the phone; its name and position change. */
@Serializable
data class Place(
    val id: String, val name: String, val region: String = "", val lat: Double = 0.0, val lon: Double = 0.0,
    /** Its time zone, once a source has told. */
    val zone: String? = null,
    val here: Boolean = false,
    /** Where its forecast comes from, if not from the source that the settings name. */
    val source: Source? = null,
) {
    /** False for the phone's place before it was found. */
    val known get() = !here || lat != 0.0 || lon != 0.0

    companion object {
        val Here = Place("here", "", here = true)
    }
}

/** Who makes the forecast. None of them needs a key or an account. */
@Serializable
enum class Source(val title: String, val link: String) {
    OpenMeteo("Open-Meteo", "https://open-meteo.com/"),
    MetNorway("MET Norway", "https://www.yr.no/"),
}

/**
 * The weather in one hour, or in the [span] hours from [time] on (s since 1970) where the source has no more detail. Units are
 * the same everywhere: °C, m/s, mm, cm of snow, hPa, m, percent. [code] is a [Sky]'s number, as the WMO counts them.
 */
@Serializable
data class Hour(
    val time: Long, val span: Int = 1, val code: Int? = null, val day: Boolean = true,
    val temp: Double? = null, val feels: Double? = null, val high: Double? = null, val low: Double? = null,
    val rain: Double? = null, val snow: Double? = null, val chance: Int? = null,
    val wind: Double? = null, val gust: Double? = null, val from: Double? = null,
    val uv: Double? = null, val humidity: Int? = null, val dew: Double? = null, val pressure: Double? = null,
    val clouds: Int? = null, val visibility: Double? = null, val sun: Int? = null,
) {
    val end get() = time + span * HOUR
}

/** How hard it rains or snows in the [minutes] from [time] on, in mm in an hour. */
@Serializable
data class Slot(val time: Long, val minutes: Int, val rate: Double)

/** What is in the air, in µg/m³. */
@Serializable
data class Air(
    val time: Long, val pm25: Double? = null, val pm10: Double? = null, val o3: Double? = null, val no2: Double? = null, val so2: Double? = null, val co: Double? = null,
)

@Serializable
enum class Severity { Unknown, Minor, Moderate, Severe, Extreme }

/** An official warning; [end] may be missing. */
@Serializable
data class Alert(
    val id: String, val title: String, val severity: Severity = Severity.Unknown, val start: Long? = null, val end: Long? = null,
    val text: String = "", val advice: String = "", val sender: String = "", val link: String = "",
) {
    fun over(now: Long) = end != null && end <= now
}

/** A forecast as its source gave it. [now] is a report of the moment, which not every source has. */
@Serializable
data class Forecast(val source: Source, val taken: Long, val now: Hour? = null, val hours: List<Hour> = emptyList(), val slots: List<Slot> = emptyList(), val zone: String? = null)

/** What is known of the air, and when it was asked. */
@Serializable
data class AirReport(val taken: Long, val hours: List<Air> = emptyList(), val zone: String? = null)

/** The warnings, and when they were asked for. */
@Serializable
data class AlertReport(val taken: Long, val alerts: List<Alert> = emptyList())

/** Everything known about one place. The parts come from different sites, so each may be missing or older than the others. */
@Serializable
data class Weather(val lat: Double, val lon: Double, val forecast: Forecast? = null, val air: AirReport? = null, val alerts: AlertReport? = null) {
    /** The weather at [time], from the report of the moment if that is recent enough, and else from the hour. */
    fun at(time: Long): Hour? {
        val hour = forecast?.hours?.lastOrNull { it.time <= time && it.end > time }
        val now = forecast?.now?.takeIf { time - it.time in -HOUR..HOUR } ?: return hour
        // The report has no chance of rain, and may lack more that the hour has.
        return hour?.let { now.copy(chance = now.chance ?: it.chance, uv = now.uv ?: it.uv, visibility = now.visibility ?: it.visibility, day = it.day) } ?: now
    }

    /** The hours from the one that holds [time] on, at most [count] of them. The first tells what was seen, if the source has that. */
    fun next(time: Long, count: Int = 24): List<Hour> = forecast?.hours.orEmpty().filter { it.end > time }.take(count).map { if (it.time <= time) at(time)?.copy(time = it.time, span = it.span) ?: it else it }

    fun airAt(time: Long): Air? = air?.hours?.lastOrNull { it.time <= time && time - it.time < 2 * HOUR }

    fun alertsAt(time: Long): List<Alert> = alerts?.alerts.orEmpty().filter { !it.over(time) }.sortedWith(compareByDescending<Alert> { it.severity }.thenBy { it.start ?: 0 })
}

const val HOUR = 3600L
const val DAY = 24 * HOUR
