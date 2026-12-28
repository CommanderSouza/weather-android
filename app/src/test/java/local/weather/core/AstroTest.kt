package local.weather.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AstroTest {
    private fun assertNear(expected: String, actual: Long?) = assertTrue(abs(Instant.parse(expected).epochSecond - assertNotNull(actual)) < 180, "${Instant.ofEpochSecond(actual!!)}")

    @Test fun `the sun over London at midsummer`() {
        val sun = Astro.sun(51.51, -0.13, LocalDate.of(2026, 6, 21), ZoneId.of("Europe/London"))
        assertNear("2026-06-21T03:43:00Z", sun.rise)
        assertNear("2026-06-21T20:21:00Z", sun.set)
        assertTrue(Astro.light(51.51, -0.13, Instant.parse("2026-06-21T12:00:00Z").epochSecond))
        assertTrue(!Astro.light(51.51, -0.13, Instant.parse("2026-06-21T23:30:00Z").epochSecond))
    }

    @Test fun `where the sun does not set`() {
        val sun = Astro.sun(69.65, 18.96, LocalDate.of(2026, 6, 21), ZoneId.of("Europe/Oslo"))
        assertEquals(Astro.Arc(null, null, up = true), sun)
        assertTrue(!Astro.sun(69.65, 18.96, LocalDate.of(2026, 12, 21), ZoneId.of("Europe/Oslo")).up)
    }

    /** New moon on 12 August 2026, the day of an eclipse of the sun, and full on the 28th, that of one of the moon. */
    @Test fun `the moon's phases`() {
        assertEquals(Astro.Phase(0, 0), Astro.phase(Instant.parse("2026-08-12T17:40:00Z").epochSecond))
        assertEquals(Astro.Phase(4, 100), Astro.phase(Instant.parse("2026-08-28T04:20:00Z").epochSecond))
        assertEquals(2, Astro.phase(Instant.parse("2026-08-20T02:46:00Z").epochSecond).part)
    }
}
