package local.weather.core

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DaysTest {
    private val zone = ZoneId.of("America/Sao_Paulo")
    private val midnight = LocalDate.of(2026, 12, 28).atStartOfDay(zone).toEpochSecond()
    private fun hour(h: Int, sky: Sky = Sky.Clear, span: Int = 1) = Hour(midnight + h * HOUR, span, sky.code, h % 24 in 6..18, 15.0 + h % 24, rain = if (sky.wet) 1.0 else 0.0)
    private fun forecast(hours: List<Hour>, now: Hour? = null) = Forecast(Source.OpenMeteo, midnight, now, hours)

    @Test fun `days go from midnight to midnight at the place`() {
        val days = forecast((-3..50).map { hour(it) }).days(zone)
        assertEquals(listOf(27, 28, 29), days.map { it.date.dayOfMonth }, "three hours of the 30th are no day")
        assertEquals(24, days[1].hours.size)
        assertEquals(38.0, days[1].high)
        assertEquals(15.0, days[1].low)
    }

    @Test fun `what falls counts before what hangs there`() {
        fun sky(vararg some: Pair<Sky, Int>) = Sky.over(some.flatMap { (sky, count) -> List(count) { hour(8, sky) } })
        assertEquals(Sky.Clear, sky(Sky.Clear to 11, Sky.PartlyCloudy to 1))
        assertEquals(Sky.PartlyCloudy, sky(Sky.Clear to 6, Sky.Cloudy to 6))
        assertEquals(Sky.Cloudy, sky(Sky.Cloudy to 11, Sky.LightRain to 1))
        assertEquals(Sky.Rain, sky(Sky.Cloudy to 8, Sky.LightRain to 1, Sky.Rain to 1, Sky.HeavyRain to 1))
        assertEquals(Sky.Thunderstorm, sky(Sky.Rain to 10, Sky.Thunderstorm to 2))
        assertEquals(Sky.Fog, sky(Sky.Fog to 6, Sky.Clear to 6))
        assertNull(Sky.over(emptyList()))
        assertEquals(Sky.HeavyRain, Sky.over(listOf(hour(6, Sky.HeavyRain, 6), hour(12, Sky.Cloudy, 6))))
    }

    @Test fun `the report of the moment ages`() {
        val now = Hour(midnight + 10 * HOUR + 600, code = 3, temp = 1.0)
        val weather = Weather(0.0, 0.0, forecast((0..23).map { hour(it).copy(chance = it) }, now))
        assertEquals(1.0, weather.at(now.time + 1800)!!.temp)
        assertEquals(10, weather.at(now.time + 1800)!!.chance)
        assertEquals(27.0, weather.at(now.time + 2 * HOUR)!!.temp)
        assertNull(weather.at(midnight + 40 * HOUR))
        assertEquals(14, weather.next(now.time).size)
    }

    @Test fun `rain ahead`() {
        fun slots(vararg rates: Double) = rates.mapIndexed { i, rate -> Slot(midnight + i * 900, 15, rate) }
        val now = midnight + 60
        assertNull(Rain.ahead(slots(0.0, 0.05, 0.0), now))
        assertEquals(Rain.Starts(midnight + 900, midnight + 2700), Rain.ahead(slots(0.0, 1.0, 2.0, 0.0), now))
        assertEquals(Rain.Starts(midnight + 900, null), Rain.ahead(slots(0.0, 1.0), now))
        assertEquals(Rain.Stops(midnight + 900), Rain.ahead(slots(1.0, 0.0), now))
        assertEquals(Rain.Lasts, Rain.ahead(slots(1.0, 1.0), now))
        assertNull(Rain.ahead(slots(1.0, 1.0), midnight + 3 * HOUR), "old slots say nothing")
        assertNull(Rain.ahead(slots(1.0, 1.0), midnight - 60))
    }

    @Test fun `warnings that are over are gone, and the worst comes first`() {
        val weather = Weather(0.0, 0.0, alerts = AlertReport(0, listOf(Alert("a", "a", Severity.Minor, 5, 100), Alert("b", "b", Severity.Severe, 6, null), Alert("c", "c", Severity.Extreme, 1, 9))))
        assertEquals(listOf("b", "a"), weather.alertsAt(10).map { it.id })
    }

    @Test fun `positions that are typed or linked`() {
        assertEquals(Place("-25.43,-49.27", "-25.43, -49.27", "", -25.4289, -49.2671), Asked.coordinates("-25.4289, -49.2671"))
        assertEquals("Curitiba centro", Asked.coordinates("-25.4289 -49.2671 Curitiba centro")!!.name)
        for (text in listOf("São Paulo", "95, 10", "10, 200", "10", "")) assertNull(Asked.coordinates(text), text)
        assertEquals("-25.43,-49.27", Asked.link("geo:-25.4289,-49.2671?z=11").first!!.id)
        assertEquals("Praça", Asked.link("geo:0,0?q=-25.4289,-49.2671(Praça)").first!!.name)
        assertEquals("Curitiba, Brazil", Asked.link("geo:0,0?q=Curitiba, Brazil").second)
    }

    @Test fun `units and what the wind is called`() {
        assertEquals(68.0, Degrees.Fahrenheit.of(20.0))
        assertEquals(36.0, Speed.Kmh.of(10.0))
        assertEquals(listOf(0, 1, 5, 12, 12), listOf(0.1, 1.0, 9.5, 33.0, 60.0).map(Feel::beaufort))
        assertEquals(listOf(0, 0, 1, 4, 7, 0), listOf(0.0, 359.0, 45.0, 180.0, -45.0, 720.0).map(::octant))
        assertEquals(Units(), Units.of("BR"))
    }

    @Test fun `blocks keep an order, and new ones are not lost`() {
        val old = Settings(blocks = listOf(Block.Days, Block.Hours))
        assertEquals(Block.entries.size, old.order.size)
        assertEquals(Block.Hours, old.move(Block.Hours, up = true).order.first())
        assertEquals(old.order, old.move(Block.Days, up = true).order)
        assertTrue(old.move(Block.Days, up = false).order.take(2) == listOf(Block.Hours, Block.Days))
    }

    @Test fun `steadman feels like it should`() {
        assertEquals(35.5, Feel.temperature(32.0, 60.0, 2.0), 1.5)
        assertEquals(-9.0, Feel.temperature(0.0, 80.0, 10.0), 1.5)
    }
}
