package local.weather.android

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import local.weather.core.BadAnswerException
import local.weather.core.HOUR
import local.weather.core.Place
import local.weather.core.Units
import local.weather.core.Weather
import local.weather.core.days
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun show(units: Units = Units(), language: String = "en-US"): Show {
        val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }
        return Show(context.createConfigurationContext(config), units, Sample.zone)
    }

    @Test fun `Escale gets every list in one length, from the hour before this on`() {
        val shared = ShareWithEscale.bundle(context, Sample.town, Sample.weather, Sample.now)
        assertTrue(shared.getBoolean("ready"))
        assertEquals("Curitiba", shared.getString("place"))
        assertEquals("Open-Meteo", shared.getString("source"))
        val times = shared.getLongArray("times")!!
        assertEquals((Sample.midnight + 13 * HOUR) * 1000, times.first())
        for (name in listOf("temperatures", "rain", "winds", "directions", "pressures", "uv")) assertEquals(times.size, shared.getDoubleArray(name)!!.size, name)
        for (name in listOf("icons", "chances", "humidities", "clouds")) assertEquals(times.size, shared.getIntArray(name)!!.size, name)
        assertEquals(times.size, shared.getStringArray("conditions")!!.size)
        assertEquals(times.size, shared.getBooleanArray("nights")!!.size)
        assertEquals(25.6, shared.getDoubleArray("temperatures")!![1], "the running hour tells what was seen")
        assertEquals("Thunderstorm", shared.getStringArray("conditions")!![0])
    }

    @Test fun `without a forecast Escale is told to wait`() {
        assertFalse(ShareWithEscale.bundle(context, Sample.town, Weather(0.0, 0.0), Sample.now).getBoolean("ready"))
        assertFalse(ShareWithEscale.bundle(context, Sample.town, Sample.weather, Sample.now + 30 * 24 * HOUR).getBoolean("ready"), "too old to say anything")
    }

    @Test fun `numbers as people write them`() {
        assertEquals("26°", show().degrees(25.6))
        assertEquals("0°", show().degrees(-0.3))
        assertEquals("78°", show(Units.of("US")).degrees(25.6))
        assertEquals("5°", show(Units.of("US")).difference(-2.8))
        assertEquals("36 km/h", show().speed(10.0))
        assertEquals("5 Bft", show(Units(speed = local.weather.core.Speed.Beaufort)).speed(10.0))
        assertEquals("1,3 mm", show(language = "pt-BR").fall(1.26))
        assertEquals("12 mm", show().fall(12.4))
        assertEquals("0 mm", show().fall(0.02))
        assertEquals("0.05 in", show(Units.of("US")).fall(1.26))
        assertEquals("29.92 inHg", show(Units.of("US")).pressure(1013.25))
        assertEquals("9.7 km", show().length(9700.0))
    }

    @Test fun `the news of a day in one line`() {
        val day = Sample.weather.forecast!!.days(Sample.zone)[1]
        assertEquals("Thunderstorm, 16° to 27°, 94% chance of rain, 26 mm", News.summary(context, show(), day))
    }

    @Test fun `the next time for the news`() {
        val noon = ZonedDateTime.of(2026, 3, 18, 12, 0, 0, 0, Sample.zone)
        assertEquals(noon.plusHours(8), DayNews.next(20 * 60, noon))
        assertEquals(noon.plusHours(19), DayNews.next(7 * 60, noon))
        assertEquals(noon.plusDays(1), DayNews.next(12 * 60, noon))
    }

    @Test fun `what went wrong`() {
        assertEquals(Trouble.Busy, Station.trouble(RefusedException(429)))
        assertEquals(Trouble.Busy, Station.trouble(RefusedException(503)))
        assertEquals(Trouble.Refused, Station.trouble(RefusedException(403)))
        assertEquals(Trouble.Unreadable, Station.trouble(BadAnswerException("x")))
        assertEquals(Trouble.Offline, Station.trouble(IOException("x")))
    }

    @Test fun `OpenStreetMap names a town and its state`() {
        assertEquals("Santos" to "São Paulo, Brazil", Here.read("""{"address":{"municipality":"Região","city":"Santos","state":"São Paulo","country":"Brazil"}}"""))
        assertEquals("Berlin" to "Germany", Here.read("""{"address":{"city":"Berlin","state":"Berlin","country":"Germany"}}"""))
        assertNull(Here.read("""{"error":"Unable to geocode"}"""))
    }

    @Test fun `Escale finds the app as the one for the weather`() {
        val main = android.content.ComponentName(context, MainActivity::class.java)
        val filters: List<IntentFilter> = shadowOf(context.packageManager).getIntentFiltersForActivity(main)
        assertTrue(filters.any { it.hasCategory(Intent.CATEGORY_APP_WEATHER) && it.hasAction(Intent.ACTION_MAIN) })
        assertTrue(filters.any { it.hasAction(Intent.ACTION_SEARCH) })
    }

    @Test fun `every sky has its words and one of Escale's icons`() {
        for (sky in local.weather.core.Sky.entries) assertTrue(context.getString(sky.text).isNotEmpty() && sky.icon in listOf(0, 1, 3, 4, 5, 6, 11, 12, 13, 14, 17, 18, 20))
    }

    @Test fun `a place without a name is where the phone is`() = assertEquals("Where I am", Place.Here.title(context))
}
