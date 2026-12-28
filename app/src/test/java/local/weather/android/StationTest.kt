package local.weather.android

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import local.weather.core.BadAnswerException
import local.weather.core.Settings
import local.weather.core.Weather
import local.weather.core.json
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StationTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val asked = mutableListOf<Map<String, List<String>>>()
    private val http = Http("0.1.0")
    private fun url(path: String) = "http://127.0.0.1:${server.address.port}/$path"

    @Before fun start() {
        server.createContext("/") { exchange ->
            asked += exchange.requestHeaders.toMap()
            val (code, body) = when (exchange.requestURI.path) {
                "/fine" -> 200 to "{\"a\":\"São\"}".toByteArray()
                "/long" -> 200 to ByteArray(9_000_000) { 32 }
                else -> 429 to ByteArray(0)
            }
            runCatching {
                exchange.sendResponseHeaders(code, body.size.toLong().let { if (it == 0L) -1 else it })
                exchange.responseBody.use { it.write(body) }
            }
        }
        server.start()
    }

    @After fun stop() = server.stop(0)

    @Test fun `a site learns which app asks and nothing more`() = runBlocking {
        assertEquals("{\"a\":\"São\"}", http.get(url("fine")))
        val headers = asked.single()
        assertEquals(listOf("weather-android/0.1.0 (+https://github.com/CommanderSouza/weather-android)"), headers["User-agent"])
        assertEquals(emptyList(), headers.keys.filter { it.lowercase() in listOf("cookie", "accept-language", "referer", "from") })
    }

    @Test fun `refusals and endless answers end`() = runBlocking<Unit> {
        assertEquals(429, assertFailsWith<RefusedException> { http.get(url("busy")) }.code)
        assertFailsWith<BadAnswerException> { http.get(url("long")) }
    }

    /** The way of a forecast from the sites to the state, with sites that are made up. */
    @Test fun `a place gets its weather, once, and keeps it when the sites are gone`() = runBlocking {
        val hour = now() / 3600 * 3600
        fun column(name: String, value: Any) = "\"$name\":${List(48) { value }}"
        val times = "\"time\":${List(48) { hour + (it - 1) * 3600 }}"
        val urls = java.util.Collections.synchronizedList(mutableListOf<String>())
        var gone = false
        val warnings = "[\"0b5c1c1e-7a55-4a0b-9d5e-0a8a4a2d3f11\"]"
        Station.init(context)
        Station.ready()
        Station.http = Web { url ->
            urls += url
            if (gone) throw java.net.UnknownHostException("gone")
            when {
                "/v1/forecast" in url -> "{\"timezone\":\"Europe/Lisbon\",\"hourly\":{$times,${column("temperature_2m", 12.5)},${column("weather_code", 3)}}}"
                "air-quality" in url -> "{\"timezone\":\"Europe/Lisbon\",\"hourly\":{$times,${column("pm2_5", 10)}}}"
                "alert/area" in url -> warnings
                "/alert/" in url -> "<alert><info><category>Met</category><event>Wind</event><severity>Severe</severity></info></alert>"
                else -> throw RefusedException(404)
            }
        }
        val place = Sample.lisbon.copy(zone = null)
        Station.add(place)
        Station.look(place.id).join()
        var state = Station.state.value
        assertEquals(12.5, state.weather(place)!!.at(now())!!.temp)
        assertEquals("Europe/Lisbon", state.places.single().zone)
        assertEquals(listOf("Wind"), state.weather(place)!!.alertsAt(now()).map { it.title })
        assertEquals(emptyMap(), state.troubles[place.id])
        assertEquals(4, urls.size, "$urls")

        Station.look(place.id).join()
        Station.look(place.id, now = true).join()
        assertEquals(4, urls.size, "nothing is old yet")

        gone = true
        Station.change { it.copy(source = local.weather.core.Source.MetNorway) }
        Station.look(place.id, now = true).join()
        state = Station.state.value
        assertEquals(Trouble.Offline, state.troubles[place.id]!![Part.Forecast])
        assertEquals(12.5, state.weather(place)!!.at(now())!!.temp, "the old one stays until there is a new one")

        Station.remove(place)
        assertEquals(emptyList(), Station.state.value.places)
        Station.change { Settings() }
    }

    @Test fun `what is kept can be read again`() {
        val weathers = MapSerializer(String.serializer(), Weather.serializer())
        assertEquals(Sample.state.weathers, json.decodeFromString(weathers, json.encodeToString(weathers, Sample.state.weathers)))
        assertEquals(Sample.state.settings, json.decodeFromString(Settings.serializer(), json.encodeToString(Settings.serializer(), Sample.state.settings)))
        // From a version that knew more, and one that knew less
        assertEquals(Settings(hours = 3), json.decodeFromString(Settings.serializer(), """{"hours":3,"later":true}"""))
    }
}
