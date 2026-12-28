package local.weather.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The answers here are written by hand after what the sites document; none of them was recorded. */
class SourcesTest {
    private val start = 1_798_340_400L // a full hour
    private fun times(count: Int, step: Long = HOUR, from: Long = start) = List(count) { from + it * step }.joinToString(",", "[", "]")

    private val openMeteo = """{"latitude":-25.5,"longitude":-49.25,"utc_offset_seconds":-10800,"timezone":"America/Sao_Paulo",
        "current":{"time":${start + 900},"interval":900,"temperature_2m":21.4,"apparent_temperature":22.9,"weather_code":80,"is_day":1,"wind_speed_10m":3.2,"wind_direction_10m":95,"wind_gusts_10m":7.1,"relative_humidity_2m":83,"dew_point_2m":18.4,"pressure_msl":1014.2,"cloud_cover":88,"visibility":24140.0,"precipitation":0.4},
        "minutely_15":{"time":${times(4, 900, start + 900)},"precipitation":[0.0,0.0,0.5,null]},
        "hourly":{"time":${times(4)},"temperature_2m":[21.0,22.5,23.0,null],"apparent_temperature":[22.0,23.0,24.0,null],"precipitation_probability":[5,60,80,null],
          "precipitation":[0.0,1.2,3.4,null],"snowfall":[0,0,0,null],"weather_code":[2,61,95,null],"wind_speed_10m":[1,2,3,null],"wind_direction_10m":[90,100,110,null],"wind_gusts_10m":[4,5,6,null],
          "uv_index":[3.1,4.0,5.2,null],"is_day":[1,1,0,null],"relative_humidity_2m":[80,75,70,null],"dew_point_2m":[17,17,17,null],"pressure_msl":[1014,1013,1012,null],"cloud_cover":[50,90,100,null],
          "visibility":[24140,9000,3000,null],"sunshine_duration":[0,1800,0,null]}}"""

    @Test fun `Open-Meteo's sums belong to the hour before their time`() {
        val forecast = OpenMeteo.forecast(openMeteo, start)
        assertEquals("America/Sao_Paulo", forecast.zone)
        assertEquals(3, forecast.hours.size, "an hour without a temperature is not one")
        val first = forecast.hours.first()
        assertEquals(21.0, first.temp)
        assertEquals(1.2, first.rain)
        assertEquals(60, first.chance)
        assertEquals(61, first.code)
        assertEquals(1800, first.sun)
        assertEquals(1.0, first.wind)
        assertEquals(5.0, first.gust)
        assertTrue(first.day && !forecast.hours[2].day)
        assertEquals(95, forecast.hours[2].code, "the last hour keeps its own code")
        assertEquals(null, forecast.hours[2].rain)
    }

    @Test fun `Open-Meteo's moment and quarters`() {
        val forecast = OpenMeteo.forecast(openMeteo, start)
        assertEquals(Sky.LightShowers, Sky.of(forecast.now!!.code))
        assertEquals(83, forecast.now!!.humidity)
        assertEquals(listOf(Slot(start, 15, 0.0), Slot(start + 900, 15, 0.0), Slot(start + 1800, 15, 2.0)), forecast.slots)
    }

    @Test fun `a refusal is told`() {
        val refused = assertFailsWith<BadAnswerException> { OpenMeteo.forecast("""{"error":true,"reason":"Daily API request limit exceeded."}""", 0) }
        assertEquals("Daily API request limit exceeded.", refused.message)
        for (answer in listOf("", "<html>", "[]", "{}", """{"hourly":{"time":[]}}""")) assertFailsWith<BadAnswerException>(answer) { OpenMeteo.forecast(answer, 0) }
    }

    @Test fun `only two decimals of a position leave the phone`() {
        val urls = listOf(OpenMeteo.forecastUrl(-25.428954, -49.267137), OpenMeteo.airUrl(-25.428954, -49.267137), MetNorway.forecastUrl(-25.428954, -49.267137))
        for (url in urls) assertTrue("-25.43" in url && "-49.27" in url && "428" !in url && "267" !in url, url)
        val near = Warnings.listUrl(-25.428954, -49.267137)
        assertTrue("min_lat=-25.435&max_lat=-25.425&min_lon=-49.275&max_lon=-49.265" in near, near)
    }

    @Test fun `places are found once and say where they are`() {
        val found = OpenMeteo.places(
            """{"results":[{"id":1,"name":"Lisboa","latitude":38.71667,"longitude":-9.13333,"timezone":"Europe/Lisbon","country":"Portugal","admin1":"Lisboa"},
            {"id":2,"name":"Lisboa","latitude":38.717,"longitude":-9.133,"country":"Portugal"},{"id":3,"name":"Lisbon","latitude":44.03,"longitude":-70.1,"country":"United States","admin1":"Maine"},{"name":"Nowhere"}],"generationtime_ms":0.5}""",
        )
        assertEquals(listOf("Portugal", "Maine, United States"), found.map { it.region })
        assertEquals("Europe/Lisbon", found[0].zone)
        assertEquals(emptyList(), OpenMeteo.places("""{"generationtime_ms":0.5}"""))
    }

    @Test fun `the air has an index, the worst of the four`() {
        val report = OpenMeteo.air("""{"timezone":"UTC","hourly":{"time":${times(2)},"pm2_5":[10.0,null],"pm10":[15.0,null],"ozone":[50.0,null],"nitrogen_dioxide":[5.0,null],"sulphur_dioxide":[900,3],"carbon_monoxide":[120,120]}}""", start)
        assertEquals(1, report.hours.size)
        assertEquals(35, report.hours.single().index) // PM2.5: half way from 20 to 50
        assertEquals(20, Pollutant.Pm10.index(report.hours.single()))
        assertEquals(1, Pollutant.level(35))
        assertEquals(500, Pollutant.Pm25.index(Air(0, pm25 = 300.0)))
    }

    private fun met(time: String, period: String) = """{"time":"$time","data":{"instant":{"details":{"air_pressure_at_sea_level":1013.4,"air_temperature":20.0,"cloud_area_fraction":63.3,"dew_point_temperature":14.4,"relative_humidity":70.0,"ultraviolet_index_clear_sky":4.4,"wind_from_direction":95.7,"wind_speed":2.0}},$period}}"""

    @Test fun `MET Norway by the hour and then every six`() {
        val hour = """"next_12_hours":{"summary":{"symbol_code":"rain"},"details":{}},"next_1_hours":{"summary":{"symbol_code":"lightrainshowers_day"},"details":{"precipitation_amount":0.3,"probability_of_precipitation":41.6}},"next_6_hours":{"summary":{"symbol_code":"rain"},"details":{"air_temperature_max":24.0,"air_temperature_min":18.0,"precipitation_amount":4.0}}"""
        val six = """"next_6_hours":{"summary":{"symbol_code":"rain"},"details":{"air_temperature_max":24.0,"air_temperature_min":18.0,"precipitation_amount":4.0}}"""
        val answer = """{"type":"Feature","properties":{"meta":{"updated_at":"2026-12-27T20:00:00Z"},"timeseries":[${met("2026-12-27T21:00:00Z", hour)},${met("2026-12-27T22:00:00Z", six)},${met("2026-12-28T00:00:00Z", six)},{"time":"2026-12-28T06:00:00Z","data":{"instant":{"details":{"air_temperature":1.0}}}}]}}"""
        val forecast = MetNorway.forecast(answer, 7) { it < Instant.parse("2026-12-27T22:00:00Z").epochSecond }
        assertEquals(listOf(1, 2, 6), forecast.hours.map { it.span })
        val (first, second) = forecast.hours
        assertEquals(Sky.LightShowers, Sky.of(first.code))
        assertEquals(42, first.chance)
        assertEquals(null, first.high)
        assertEquals(24.0, second.high)
        assertTrue(first.day && !second.day)
        assertEquals(20.0, first.feels!!, 1.0)
        assertFailsWith<BadAnswerException> { MetNorway.forecast("{}", 0) { true } }
        assertFailsWith<BadAnswerException> { MetNorway.forecast("403 Forbidden", 0) { true } }
    }

    @Test fun `every symbol of MET Norway means something`() {
        val names = listOf("clearsky", "fair", "partlycloudy", "cloudy", "fog") + listOf("rain", "sleet", "snow").flatMap { what ->
            listOf("", "light", "heavy").flatMap { listOf("$it$what", "$it${what}showers", "$it${what}andthunder", "$it${what}showersandthunder") }
        } + listOf("lightssleetshowersandthunder", "lightssnowshowersandthunder")
        for (name in names) assertTrue(Sky.of(MetNorway.code("${name}_night")) != null, name)
        assertEquals(Sky.HeavyRain.code, MetNorway.code("heavyrain"))
        assertEquals(Sky.LightSnow.code, MetNorway.code("lightsnow"))
        assertEquals(Sky.SleetShowers.code, MetNorway.code("lightsleetshowers_day"))
        assertNull(MetNorway.code("frogs"))
        assertNull(MetNorway.code(null))
    }
}
