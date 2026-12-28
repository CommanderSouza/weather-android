package local.weather.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlin.math.roundToInt

/** MET Norway's Locationforecast, the one behind yr.no: the whole world, by the hour for two or three days and then every six. */
object MetNorway {
    /** Its terms ask every app to say who it is; nothing about the user is in it. */
    fun forecastUrl(lat: Double, lon: Double) = "https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=${coordinate(lat)}&lon=${coordinate(lon)}"

    /** [day] tells whether the sun is up at a time, as only some of the symbols do. */
    fun forecast(answer: String, taken: Long, day: (Long) -> Boolean): Forecast {
        val root = try {
            json.parseToJsonElement(answer)
        } catch (e: IllegalArgumentException) {
            throw BadAnswerException("Not JSON", e)
        }
        val series = root["properties"]["timeseries"] as? JsonArray ?: throw BadAnswerException("No hours in the forecast")
        val hours = series.mapNotNull { entry ->
            val time = try {
                Instant.parse(entry["time"].text ?: return@mapNotNull null).epochSecond
            } catch (e: DateTimeParseException) {
                return@mapNotNull null
            }
            val data = entry["data"]
            val moment = data["instant"]["details"]
            val (span, period) = data["next_1_hours"]?.let { 1 to it } ?: data["next_6_hours"]?.let { 6 to it } ?: return@mapNotNull null
            val temp = moment["air_temperature"].number ?: return@mapNotNull null
            val humidity = moment["relative_humidity"].number
            val wind = moment["wind_speed"].number
            Hour(
                time, span, code(period["summary"]["symbol_code"].text), day(time),
                temp, humidity?.let { Feel.temperature(temp, it, wind ?: 0.0) },
                if (span > 1) period["details"]["air_temperature_max"].number else null, if (span > 1) period["details"]["air_temperature_min"].number else null,
                period["details"]["precipitation_amount"].number, null, period["details"]["probability_of_precipitation"].number?.roundToInt(),
                wind, moment["wind_speed_of_gust"].number, moment["wind_from_direction"].number,
                moment["ultraviolet_index_clear_sky"].number, humidity?.roundToInt(), moment["dew_point_temperature"].number, moment["air_pressure_at_sea_level"].number, moment["cloud_area_fraction"].number?.roundToInt(),
            )
        }
        if (hours.isEmpty()) throw BadAnswerException("No hours in the forecast")
        // Where the steps grow, one may reach into the next.
        val even = hours.mapIndexed { i, hour -> hours.getOrNull(i + 1)?.let { next -> hour.copy(span = ((next.time - hour.time) / HOUR).toInt().coerceIn(1, hour.span)) } ?: hour }
        return Forecast(Source.MetNorway, taken, null, even)
    }

    /** A symbol of yr.no as a number of [Sky]. Two of their names have a typing error, which is part of the interface. */
    internal fun code(symbol: String?): Int? {
        val name = symbol?.substringBefore('_') ?: return null
        val sky = when {
            "thunder" in name -> Sky.Thunderstorm
            name == "clearsky" -> Sky.Clear
            name == "fair" -> Sky.MostlyClear
            name == "partlycloudy" -> Sky.PartlyCloudy
            name == "cloudy" -> Sky.Cloudy
            name == "fog" -> Sky.Fog
            else -> {
                val light = name.startsWith("light")
                val heavy = name.startsWith("heavy")
                val showers = name.endsWith("showers")
                when {
                    "sleet" in name -> if (showers) if (heavy) Sky.HeavySleetShowers else Sky.SleetShowers else if (light) Sky.LightSleet else Sky.Sleet
                    "snow" in name -> if (showers) if (heavy) Sky.HeavySnowShowers else Sky.SnowShowers else if (light) Sky.LightSnow else if (heavy) Sky.HeavySnow else Sky.Snow
                    "rain" in name -> if (showers) if (light) Sky.LightShowers else if (heavy) Sky.HeavyShowers else Sky.Showers else if (light) Sky.LightRain else if (heavy) Sky.HeavyRain else Sky.Rain
                    else -> return null
                }
            }
        }
        return sky.code
    }
}

internal operator fun JsonElement?.get(name: String): JsonElement? = (this as? JsonObject)?.get(name)
internal val JsonElement?.number: Double? get() = (this as? kotlinx.serialization.json.JsonPrimitive)?.jsonPrimitive?.doubleOrNull
internal val JsonElement?.text: String? get() = (this as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
