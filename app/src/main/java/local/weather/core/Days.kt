package local.weather.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One day of a forecast, from midnight to midnight at the place. */
data class Day(val date: LocalDate, val hours: List<Hour>) {
    val high = hours.mapNotNull { it.high ?: it.temp }.maxOrNull()
    val low = hours.mapNotNull { it.low ?: it.temp }.minOrNull()
    val feelsHigh = hours.mapNotNull { it.feels }.maxOrNull()
    val feelsLow = hours.mapNotNull { it.feels }.minOrNull()
    /** The sky while the sun is up, or of the whole day where it stays down or the light is already gone. */
    val sky = Sky.over(hours.filter { it.day }.ifEmpty { hours })
    val night = Sky.over(hours.filter { !it.day })
    val rain = hours.mapNotNull { it.rain }.takeIf { it.isNotEmpty() }?.sum()
    val snow = hours.mapNotNull { it.snow }.takeIf { it.isNotEmpty() }?.sum()
    val chance = hours.mapNotNull { it.chance }.maxOrNull()
    private val windiest = hours.filter { it.wind != null }.maxByOrNull { it.wind!! }
    val wind = windiest?.wind
    val from = windiest?.from
    val gust = hours.mapNotNull { it.gust }.maxOrNull()
    val uv = hours.mapNotNull { it.uv }.maxOrNull()
    val humidity = hours.mapNotNull { it.humidity }.takeIf { it.isNotEmpty() }?.average()?.toInt()
    /** Hours of sunshine, in s. */
    val sun = hours.mapNotNull { it.sun }.takeIf { it.isNotEmpty() }?.sum()
    /** How many hours of it the source covers. */
    val covered = hours.sumOf { it.span }
}

/** The days of the forecast; the last one is left out when only a few of its hours are known. */
fun Forecast.days(zone: ZoneId): List<Day> {
    val days = hours.groupBy { Instant.ofEpochSecond(it.time).atZone(zone).toLocalDate() }.map { (date, hours) -> Day(date, hours) }
    return if (days.size > 1 && days.last().covered < 12) days.dropLast(1) else days
}

/** What the rain does in the next two hours. */
sealed interface Rain {
    /** It is dry, and rain begins at [at]; [until] it stops, if that is in sight. */
    data class Starts(val at: Long, val until: Long?) : Rain

    /** It rains and stops at [at]. */
    data class Stops(val at: Long) : Rain

    /** It rains, and goes on. */
    data object Lasts : Rain

    companion object {
        /** Less than this, in mm in an hour, nobody calls rain. */
        const val WET = 0.1

        fun ahead(slots: List<Slot>, now: Long): Rain? {
            val ahead = near(slots, now)
            val first = ahead.firstOrNull() ?: return null
            if (first.rate >= WET) return ahead.firstOrNull { it.rate < WET }?.let { Stops(it.time) } ?: Lasts
            val start = ahead.firstOrNull { it.rate >= WET } ?: return null
            return Starts(start.time, ahead.firstOrNull { it.time > start.time && it.rate < WET }?.time)
        }

        /** The slots of the next two hours; none when they are too old to say something about now. */
        fun near(slots: List<Slot>, now: Long): List<Slot> = slots.filter { it.time + it.minutes * 60 > now && it.time < now + 2 * HOUR }
            .takeIf { it.isNotEmpty() && it.first().time <= now }.orEmpty()
    }
}
