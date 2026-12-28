package local.weather.android

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import local.weather.core.Air
import local.weather.core.Block
import local.weather.core.Hour
import local.weather.core.Place
import local.weather.core.Pollutant
import local.weather.core.Severity
import local.weather.core.Sky
import local.weather.core.Speed
import local.weather.core.Units
import local.weather.core.index
import local.weather.core.octant
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Writes numbers and times as the user reads them, in the [units] chosen and by the clocks of the place. */
class Show(private val context: Context, val units: Units, val zone: ZoneId) {
    private val locale: Locale = context.resources.configuration.locales[0]
    private val clock = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hm"), locale).withZone(zone)
    private val fullHour = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "h"), locale).withZone(zone)
    private val dayAndClock = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "EEEdMMMHm" else "EEEdMMMhm"), locale).withZone(zone)
    private val shortDay = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEd"), locale)
    private val longDay = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)

    private fun number(value: Double, digits: Int = 0): String {
        val text = String.format(locale, "%.${digits}f", value)
        // "-0" is nothing anyone says
        return if (text.none { it.isDigit() && it.digitToInt() != 0 }) text.trimStart('-') else text
    }

    fun degrees(celsius: Double) = "${number(units.degrees.of(celsius))}°"

    /** A difference has no zero point, so it is only stretched. */
    fun difference(celsius: Double) = "${number(abs(units.degrees.of(celsius) - units.degrees.of(0.0)))}°"
    fun speed(ms: Double) = if (units.speed == Speed.Beaufort) "${number(units.speed.of(ms))} Bft" else "${number(units.speed.of(ms))} ${units.speed.sign}"
    fun speedAlone(ms: Double) = number(units.speed.of(ms))
    fun fall(mm: Double) = "${fallAlone(mm)} ${units.fall.sign}"
    fun fallAlone(mm: Double): String {
        val text = number(units.fall.of(mm), if (units.fall.of(mm) >= 10) 0 else units.fall.digits)
        return if (text.none { it.isDigit() && it.digitToInt() != 0 }) number(0.0) else text
    }
    fun pressure(hpa: Double) = "${number(units.press.of(hpa), units.press.digits)} ${units.press.sign}"
    fun pressureAlone(hpa: Double) = number(units.press.of(hpa), units.press.digits)
    fun length(m: Double) = "${lengthAlone(m)} ${units.length.sign}"
    fun lengthAlone(m: Double) = units.length.of(m).let { number(it, if (it < 10) 1 else 0) }
    fun percent(value: Int) = context.getString(R.string.percent, value)
    fun plain(value: Double) = number(value)

    fun time(at: Long): String = clock.format(Instant.ofEpochSecond(at))

    /** A full hour, as short as the user's clock allows; some places are half an hour off. */
    fun hour(at: Long): String = Instant.ofEpochSecond(at).let { if (it.atZone(zone).minute == 0) fullHour.format(it) else clock.format(it) }
    fun dayAndTime(at: Long): String = dayAndClock.format(Instant.ofEpochSecond(at))
    fun shortDay(date: LocalDate): String = shortDay.format(date)
    fun longDay(date: LocalDate): String = longDay.format(date).replaceFirstChar { it.titlecase(locale) }

    /** From when to when a warning holds. */
    fun period(start: Long?, end: Long?): String = when {
        start != null && end != null -> context.getString(R.string.from_to, dayAndTime(start), if (date(start) == date(end)) time(end) else dayAndTime(end))
        end != null -> context.getString(R.string.until, dayAndTime(end))
        start != null -> context.getString(R.string.from, dayAndTime(start))
        else -> ""
    }

    private fun date(at: Long) = Instant.ofEpochSecond(at).atZone(zone).toLocalDate()

    fun direction(degrees: Double): String = context.resources.getStringArray(R.array.directions)[octant(degrees)]

    /** Hours and minutes, such as those of sunshine. */
    fun lasting(seconds: Long): String = context.getString(R.string.hours_minutes, seconds / 3600, seconds % 3600 / 60)
}

val LocalShow = staticCompositionLocalOf<Show> { error("Nothing to show with") }

@Composable
fun rememberShow(units: Units, zone: ZoneId): Show {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(units, zone, context, configuration) { Show(context, units, zone) }
}

fun Place.title(context: Context) = name.ifEmpty { context.getString(R.string.here) }

@get:StringRes
val Sky.text: Int get() = when (this) {
    Sky.Clear -> R.string.sky_clear
    Sky.MostlyClear -> R.string.sky_mostly_clear
    Sky.PartlyCloudy -> R.string.sky_partly_cloudy
    Sky.Cloudy -> R.string.sky_cloudy
    Sky.Haze -> R.string.sky_haze
    Sky.Squalls -> R.string.sky_squalls
    Sky.Fog -> R.string.sky_fog
    Sky.RimeFog -> R.string.sky_rime_fog
    Sky.LightDrizzle -> R.string.sky_light_drizzle
    Sky.Drizzle -> R.string.sky_drizzle
    Sky.HeavyDrizzle -> R.string.sky_heavy_drizzle
    Sky.FreezingDrizzle, Sky.HeavyFreezingDrizzle -> R.string.sky_freezing_drizzle
    Sky.LightRain -> R.string.sky_light_rain
    Sky.Rain -> R.string.sky_rain
    Sky.HeavyRain -> R.string.sky_heavy_rain
    Sky.FreezingRain, Sky.HeavyFreezingRain -> R.string.sky_freezing_rain
    Sky.LightSleet -> R.string.sky_light_sleet
    Sky.Sleet -> R.string.sky_sleet
    Sky.LightSnow -> R.string.sky_light_snow
    Sky.Snow -> R.string.sky_snow
    Sky.HeavySnow -> R.string.sky_heavy_snow
    Sky.SnowGrains -> R.string.sky_snow_grains
    Sky.LightShowers -> R.string.sky_light_showers
    Sky.Showers -> R.string.sky_showers
    Sky.HeavyShowers -> R.string.sky_heavy_showers
    Sky.SleetShowers, Sky.HeavySleetShowers -> R.string.sky_sleet_showers
    Sky.SnowShowers -> R.string.sky_snow_showers
    Sky.HeavySnowShowers -> R.string.sky_heavy_snow_showers
    Sky.Hail -> R.string.sky_hail
    Sky.Thunderstorm -> R.string.sky_thunderstorm
    Sky.ThunderstormHail, Sky.HeavyThunderstormHail -> R.string.sky_thunderstorm_hail
}

@get:StringRes
val Severity.text: Int get() = when (this) {
    Severity.Unknown -> R.string.severity_unknown
    Severity.Minor -> R.string.severity_minor
    Severity.Moderate -> R.string.severity_moderate
    Severity.Severe -> R.string.severity_severe
    Severity.Extreme -> R.string.severity_extreme
}

@get:StringRes
val Trouble.text: Int get() = when (this) {
    Trouble.NoPermission -> R.string.trouble_permission
    Trouble.LocationOff -> R.string.trouble_location_off
    Trouble.NotFound -> R.string.trouble_not_found
    Trouble.Offline -> R.string.trouble_offline
    Trouble.Busy -> R.string.trouble_busy
    Trouble.Refused -> R.string.trouble_refused
    Trouble.Unreadable -> R.string.trouble_unreadable
}

enum class Kind { Curve, Bars }

/** What a chart can show of the hours. [least] is how high the scale goes at least, in the measure's own metric unit, so that little looks little. */
enum class Measure(@param:StringRes val title: Int, @param:DrawableRes val icon: Int, val kind: Kind, val least: Double, val value: (Hour, Air?) -> Double?, val write: (Show, Double) -> String) {
    Temperature(R.string.temperature, R.drawable.sym_device_thermostat, Kind.Curve, 0.0, { hour, _ -> hour.temp }, { show, it -> show.degrees(it) }),
    Feels(R.string.feels_like, R.drawable.sym_device_thermostat, Kind.Curve, 0.0, { hour, _ -> hour.feels }, { show, it -> show.degrees(it) }),
    Fall(R.string.rain, R.drawable.sym_rainy, Kind.Bars, 2.0, { hour, _ -> hour.rain }, { show, it -> show.fallAlone(it) }),
    Chance(R.string.chance, R.drawable.sym_rainy, Kind.Bars, 100.0, { hour, _ -> hour.chance?.toDouble() }, { show, it -> show.percent(it.roundToInt()) }),
    Wind(R.string.wind, R.drawable.sym_air, Kind.Bars, 8.0, { hour, _ -> hour.wind }, { show, it -> show.speedAlone(it) }),
    Gusts(R.string.gusts, R.drawable.sym_air, Kind.Bars, 8.0, { hour, _ -> hour.gust }, { show, it -> show.speedAlone(it) }),
    Uv(R.string.uv, R.drawable.sym_light_mode, Kind.Bars, 8.0, { hour, _ -> hour.uv }, { show, it -> show.plain(it) }),
    AirQuality(R.string.air, R.drawable.sym_forest, Kind.Bars, 60.0, { _, air -> air?.index?.toDouble() }, { show, it -> show.plain(it) }),
    Humidity(R.string.humidity, R.drawable.sym_humidity_mid, Kind.Bars, 100.0, { hour, _ -> hour.humidity?.toDouble() }, { show, it -> show.percent(it.roundToInt()) }),
    Dew(R.string.dew_point, R.drawable.sym_humidity_mid, Kind.Curve, 0.0, { hour, _ -> hour.dew }, { show, it -> show.degrees(it) }),
    Pressure(R.string.pressure, R.drawable.sym_speed, Kind.Curve, 0.0, { hour, _ -> hour.pressure }, { show, it -> show.pressureAlone(it) }),
    Clouds(R.string.clouds, R.drawable.sym_cloud, Kind.Bars, 100.0, { hour, _ -> hour.clouds?.toDouble() }, { show, it -> show.percent(it.roundToInt()) }),
    Visibility(R.string.visibility, R.drawable.sym_visibility, Kind.Bars, 10_000.0, { hour, _ -> hour.visibility }, { show, it -> show.lengthAlone(it) });

    /** The unit, where the numbers do not carry it. */
    fun unit(show: Show): String = when (this) {
        Fall -> show.units.fall.sign
        Wind, Gusts -> show.units.speed.sign
        Pressure -> show.units.press.sign
        Visibility -> show.units.length.sign
        else -> ""
    }

    /** 0 for harmless up to 5 for dangerous; null where nothing is a danger. */
    fun danger(value: Double): Int? = when (this) {
        Uv -> uvLevel(value)
        AirQuality -> Pollutant.level(value.roundToInt())
        Wind, Gusts -> when (local.weather.core.Feel.beaufort(value)) { in 0..3 -> 0; in 4..5 -> 1; in 6..7 -> 2; in 8..9 -> 3; in 10..11 -> 4; else -> 5 }
        else -> null
    }
}

/** The WHO's five classes. */
fun uvLevel(index: Double): Int = when (index.roundToInt()) { in 0..2 -> 0; in 3..5 -> 1; in 6..7 -> 2; in 8..10 -> 3; else -> 4 }

@get:StringRes
val Block.title: Int get() = when (this) {
    Block.Rain -> R.string.rain_soon
    Block.Hours -> R.string.next_hours
    Block.Days -> R.string.next_days
    Block.Wind -> R.string.wind
    Block.Air -> R.string.air
    Block.Uv -> R.string.uv
    Block.Humidity -> R.string.humidity
    Block.Pressure -> R.string.pressure
    Block.Visibility -> R.string.visibility
    Block.Sun -> R.string.sun
    Block.Moon -> R.string.moon
}
