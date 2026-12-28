package local.weather.core

import org.shredzone.commons.suncalc.MoonIllumination
import org.shredzone.commons.suncalc.MoonTimes
import org.shredzone.commons.suncalc.SunPosition
import org.shredzone.commons.suncalc.SunTimes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Where the sun and the moon are, counted on the phone; no site is asked. */
object Astro {
    /** When something rises and sets on a day, in s; null where it does not on that day. [up] is true where it never goes down. */
    data class Arc(val rise: Long?, val set: Long?, val up: Boolean = false)

    fun sun(lat: Double, lon: Double, date: LocalDate, zone: ZoneId): Arc {
        val times = SunTimes.compute().on(date.atStartOfDay(zone)).at(lat, lon).oneDay().execute()
        return Arc(times.rise?.toEpochSecond(), times.set?.toEpochSecond(), times.isAlwaysUp)
    }

    fun moon(lat: Double, lon: Double, date: LocalDate, zone: ZoneId): Arc {
        val times = MoonTimes.compute().on(date.atStartOfDay(zone)).at(lat, lon).oneDay().execute()
        return Arc(times.rise?.toEpochSecond(), times.set?.toEpochSecond(), times.isAlwaysUp)
    }

    /** Whether the sun is up, or was a moment ago: as with sunrise, its upper edge counts. */
    fun light(lat: Double, lon: Double, time: Long): Boolean = SunPosition.compute().on(Instant.ofEpochSecond(time)).at(lat, lon).execute().altitude > -0.833

    /** [part] of eight, 0 for the new moon, 2 for the first quarter and 4 for the full one; [lit] in percent. */
    data class Phase(val part: Int, val lit: Int)

    fun phase(time: Long): Phase {
        val moon = MoonIllumination.compute().on(Instant.ofEpochSecond(time)).execute()
        return Phase(((moon.phase + 180) / 45).roundToInt() % 8, (moon.fraction * 100).roundToInt())
    }
}
