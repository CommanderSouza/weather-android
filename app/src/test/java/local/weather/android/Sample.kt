package local.weather.android

import local.weather.core.Air
import local.weather.core.AirReport
import local.weather.core.Alert
import local.weather.core.AlertReport
import local.weather.core.Feel
import local.weather.core.Forecast
import local.weather.core.HOUR
import local.weather.core.Hour
import local.weather.core.Place
import local.weather.core.Severity
import local.weather.core.Sky
import local.weather.core.Slot
import local.weather.core.Source
import local.weather.core.Units
import local.weather.core.Weather
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos

/** Made-up weather for made-up days, the same on every run. */
object Sample {
    val zone: ZoneId = ZoneId.of("America/Sao_Paulo")
    val town = Place("here", "Curitiba", "Paraná, Brazil", -25.43, -49.27, zone.id, here = true)
    val lisbon = Place("38.72,-9.14", "Lisbon", "Lisbon District, Portugal", 38.72, -9.14, "Europe/Lisbon")
    val tromso = Place("69.65,18.96", "Tromsø", "Troms, Norway", 69.65, 18.96, "Europe/Oslo", source = Source.MetNorway)
    val midnight = LocalDate.of(2026, 3, 18).atStartOfDay(zone).toEpochSecond()

    /** Twenty past two in the afternoon. */
    val now = midnight + 14 * HOUR + 20 * 60

    private val skies = listOf(Sky.PartlyCloudy, Sky.Thunderstorm, Sky.Rain, Sky.LightShowers, Sky.Cloudy, Sky.Clear, Sky.MostlyClear, Sky.PartlyCloudy, Sky.Fog, Sky.HeavyRain, Sky.Clear)

    private fun hour(i: Int): Hour {
        val h = Math.floorMod(i, 24)
        val day = Math.floorDiv(i, 24) + 1
        val sky = when {
            h < 11 && skies[day].wet -> Sky.PartlyCloudy
            else -> skies[day]
        }
        val temp = 20.5 + day % 4 - 5.5 * cos((h - 3) * PI / 12)
        val wind = 1.5 + 2.5 * (1 + cos((h - 15) * PI / 12)) + day % 3
        val humidity = 72 + (18 * cos((h - 4) * PI / 12)).toInt()
        return Hour(
            midnight + i * HOUR, code = sky.code, day = h in 6..17, temp = temp, feels = Feel.temperature(temp, humidity.toDouble(), wind), rain = if (sky.wet) 0.4 + (h % 5) * 0.8 else 0.0,
            snow = 0.0, chance = if (sky.wet) 35 + (h * 7) % 60 else (h % 4) * 3, wind = wind, gust = wind * 1.9, from = (110 + i * 3) % 360.0, uv = maxOf(0.0, 9.5 * cos((h - 12) * PI / 13)), humidity = humidity,
            dew = temp - 5, pressure = 1013 + 4 * cos(i * PI / 40), clouds = if (sky.wet) 95 else 30 + (h * 5) % 40, visibility = if (sky == Sky.Fog) 700.0 else 24_000.0 - 400 * h, sun = if (h in 7..16 && !sky.wet) 3000 else 0,
        )
    }

    private val slots = listOf(0.0, 0.0, 0.0, 0.6, 2.4, 5.2, 3.1, 0.8, 0.0, 0.0).mapIndexed { i, rate -> Slot(now - 20 * 60 + 900 + i * 900, 15, rate) }
    private val hours = (-24 until 240).map(::hour)
    val warning = Alert(
        "a", "Heavy rain", Severity.Severe, now + 3 * HOUR, now + 30 * HOUR, "Rain between 30 and 60 mm in an hour or 50 and 100 mm in a day, with strong wind of 60 to 100 km/h.\n\nPower cuts, broken branches and flooded streets are likely.",
        "Do not take shelter under trees. Unplug electrical devices.\nCall Civil Defence (199) or the fire brigade (193) in need.", "Weather Service", "https://example.org/warning",
    )
    val weather = Weather(
        town.lat, town.lon, Forecast(Source.OpenMeteo, now - 600, hour(14).copy(time = now - 300, temp = 25.6, feels = 27.2), hours, slots, zone.id),
        AirReport(now - 3600, (0..100).map { Air(midnight + it * HOUR, 6.0 + it % 24, 20.0 + it % 24, 40.0 + (it % 24) * 3, 9.0, 3.0, 200.0) }),
        AlertReport(now - 600, listOf(warning, Alert("b", "Strong wind", Severity.Moderate, now - HOUR, now + 6 * HOUR))),
    )
    private fun Weather.colder(by: Double, place: Place) = copy(place.lat, place.lon, forecast!!.copy(now = null, slots = emptyList(), hours = forecast!!.hours.map { it.copy(temp = it.temp!! - by, feels = it.feels!! - by, code = if (by > 15) Sky.Snow.code else Sky.Clear.code) }), null, null)
    val state = State(
        local.weather.core.Settings(listOf(town, lisbon, tromso), units = Units(), today = 7 * 60),
        mapOf(town.id to weather, lisbon.id to weather.colder(6.0, lisbon), tromso.id to weather.colder(28.0, tromso)), loaded = true,
    )
}
