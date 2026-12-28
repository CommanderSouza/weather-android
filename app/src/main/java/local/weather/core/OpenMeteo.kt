package local.weather.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

/** A site answered something that is no answer. */
class BadAnswerException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** A position as it is sent out: two decimals, about a kilometre, which is finer than any forecast. */
fun coordinate(degrees: Double): String = String.format(Locale.ROOT, "%.2f", degrees)

/**
 * Open-Meteo: the forecast, the moment, rain by the quarter of an hour, the air, and the search for places.
 * Which fields to ask for was learned from Breezy Weather.
 */
object OpenMeteo {
    private const val NOW = "temperature_2m,apparent_temperature,weather_code,is_day,wind_speed_10m,wind_direction_10m,wind_gusts_10m,relative_humidity_2m,dew_point_2m,pressure_msl,cloud_cover,visibility,precipitation"
    private const val HOURLY = "temperature_2m,apparent_temperature,precipitation_probability,precipitation,snowfall,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index,is_day,relative_humidity_2m,dew_point_2m,pressure_msl,cloud_cover,visibility,sunshine_duration"

    /** Yesterday too, to compare with. */
    fun forecastUrl(lat: Double, lon: Double) = "https://api.open-meteo.com/v1/forecast?latitude=${coordinate(lat)}&longitude=${coordinate(lon)}" +
        "&current=$NOW&hourly=$HOURLY&minutely_15=precipitation&forecast_days=10&past_days=1&forecast_minutely_15=12&past_minutely_15=1&wind_speed_unit=ms&timeformat=unixtime&timezone=auto"

    fun airUrl(lat: Double, lon: Double) = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${coordinate(lat)}&longitude=${coordinate(lon)}" +
        "&hourly=pm2_5,pm10,ozone,nitrogen_dioxide,sulphur_dioxide,carbon_monoxide&forecast_days=5&timeformat=unixtime&timezone=auto"

    fun searchUrl(query: String, language: String) = "https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(query, "UTF-8")}&count=20&language=$language&format=json"

    fun forecast(answer: String, taken: Long): Forecast {
        val root = read(answer)
        val hourly = root["hourly"]?.let(::Columns) ?: throw BadAnswerException("No hours in the forecast")
        val now = (root["current"] as? JsonObject)?.let { current ->
            fun number(name: String) = current[name]?.jsonPrimitive?.doubleOrNull
            val time = current["time"]?.jsonPrimitive?.longOrNull ?: return@let null
            Hour(
                time, code = number("weather_code")?.toInt(), day = number("is_day") != 0.0, temp = number("temperature_2m"), feels = number("apparent_temperature"),
                rain = number("precipitation"), wind = number("wind_speed_10m"), gust = number("wind_gusts_10m"), from = number("wind_direction_10m"),
                humidity = number("relative_humidity_2m")?.roundToInt(), dew = number("dew_point_2m"), pressure = number("pressure_msl"), clouds = number("cloud_cover")?.roundToInt(), visibility = number("visibility"),
            )
        }
        val hours = hourly.time.indices.map { i ->
            // What falls, blows and shines is told for the hour before its time, so it belongs to the hour that began then.
            val next = i + 1
            Hour(
                hourly.time[i], code = (hourly["weather_code", next] ?: hourly["weather_code", i])?.toInt(), day = hourly["is_day", i] != 0.0,
                temp = hourly["temperature_2m", i], feels = hourly["apparent_temperature", i],
                rain = hourly["precipitation", next], snow = hourly["snowfall", next], chance = hourly["precipitation_probability", next]?.roundToInt(),
                wind = hourly["wind_speed_10m", i], gust = hourly["wind_gusts_10m", next], from = hourly["wind_direction_10m", i],
                uv = hourly["uv_index", i], humidity = hourly["relative_humidity_2m", i]?.roundToInt(), dew = hourly["dew_point_2m", i], pressure = hourly["pressure_msl", i],
                clouds = hourly["cloud_cover", i]?.roundToInt(), visibility = hourly["visibility", i], sun = hourly["sunshine_duration", next]?.roundToInt(),
            )
        }.filter { it.temp != null }
        if (hours.isEmpty()) throw BadAnswerException("No hours in the forecast")
        val slots = root["minutely_15"]?.let(::Columns)?.let { quarters ->
            // Told for the quarter before its time too, in mm in that quarter
            quarters.time.indices.mapNotNull { i -> quarters["precipitation", i]?.let { Slot(quarters.time[i] - 900, 15, it * 4) } }
        }
        return Forecast(Source.OpenMeteo, taken, now, hours, slots.orEmpty(), root["timezone"]?.jsonPrimitive?.contentOrNull)
    }

    fun air(answer: String, taken: Long): AirReport {
        val root = read(answer)
        val hourly = root["hourly"]?.let(::Columns) ?: throw BadAnswerException("Nothing about the air")
        val hours = hourly.time.indices.map { i ->
            Air(hourly.time[i], hourly["pm2_5", i], hourly["pm10", i], hourly["ozone", i], hourly["nitrogen_dioxide", i], hourly["sulphur_dioxide", i], hourly["carbon_monoxide", i])
        }.filter { it.index != null }
        return AirReport(taken, hours, root["timezone"]?.jsonPrimitive?.contentOrNull)
    }

    fun places(answer: String): List<Place> = (read(answer)["results"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { found ->
        fun text(name: String) = found[name]?.jsonPrimitive?.contentOrNull.orEmpty()
        val lat = found["latitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        val lon = found["longitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
        Place(placeId(lat, lon), text("name"), listOf(text("admin1"), text("country")).filter { it.isNotEmpty() && it != text("name") }.joinToString(", "), lat, lon, text("timezone").ifEmpty { null })
    }.distinctBy { it.id }

    private fun read(answer: String): JsonObject {
        val root = try {
            json.parseToJsonElement(answer) as? JsonObject
        } catch (e: IllegalArgumentException) {
            throw BadAnswerException("Not JSON", e)
        } ?: throw BadAnswerException("Not an object")
        if (root["error"]?.jsonPrimitive?.booleanOrNull == true) throw BadAnswerException(root["reason"]?.jsonPrimitive?.contentOrNull ?: "Refused")
        return root
    }

    /** Lists of equal length under their names, one of them `time`. */
    private class Columns(from: kotlinx.serialization.json.JsonElement) {
        private val columns = from as? JsonObject ?: throw BadAnswerException("Not columns")
        private val lists = HashMap<String, JsonArray?>()
        val time: List<Long> = (columns["time"] as? JsonArray).orEmpty().map { it.jsonPrimitive.longOrNull ?: throw BadAnswerException("Not a time") }
        operator fun get(name: String, i: Int): Double? = lists.getOrPut(name) { columns[name] as? JsonArray }?.getOrNull(i)?.jsonPrimitive?.doubleOrNull
    }
}

/** Two finds at the same spot are one place. */
fun placeId(lat: Double, lon: Double) = "${coordinate(lat)},${coordinate(lon)}"
