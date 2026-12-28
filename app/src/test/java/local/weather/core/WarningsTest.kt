package local.weather.core

import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WarningsTest {
    private fun info(language: String, event: String, area: String = "<polygon>-26,-50 -26,-49 -25,-49 -25,-50 -26,-50</polygon>", category: String = "Met", urgency: String = "Expected") =
        """<info><language>$language</language><category>$category</category><event>$event</event><urgency>$urgency</urgency><severity>Severe</severity><certainty>Likely</certainty>
        <onset>2026-12-28T10:00:00-03:00</onset><expires>2026-12-29T10:00:00-03:00</expires><senderName>Weather Service</senderName><headline>Headline</headline>
        <description>Up to 100 mm in a day &amp; wind.</description><instruction>Stay inside.</instruction><web>https://example.org/1</web><area><areaDesc>There</areaDesc>$area</area></info>"""

    private fun cap(vararg infos: String, type: String = "Alert", status: String = "Actual") =
        """<?xml version="1.0" encoding="UTF-8"?><alert xmlns="urn:oasis:names:tc:emergency:cap:1.2"><identifier>x</identifier><sent>2026-12-27T10:00:00-03:00</sent><status>$status</status><msgType>$type</msgType><scope>Public</scope>${infos.joinToString("")}</alert>"""

    private fun read(cap: String, language: String = "pt-BR") = Warnings.read(cap, "id", -25.43, -49.27, language)

    @Test fun `a warning in the user's language, or in English, or in what there is`() {
        val both = cap(info("en", "Heavy rain"), info("pt-BR", "Chuva intensa"))
        assertEquals("Chuva intensa", read(both)!!.title)
        assertEquals("Heavy rain", read(both, "de")!!.title)
        val alert = read(cap(info("pt", "Tempestade")), "de")!!
        assertEquals("Tempestade", alert.title)
        assertEquals(Severity.Severe, alert.severity)
        assertEquals("Up to 100 mm in a day & wind.", alert.text)
        assertEquals("Stay inside.", alert.advice)
        assertEquals(OffsetDateTime.parse("2026-12-28T13:00:00Z").toEpochSecond(), alert.start)
        assertTrue(alert.over(alert.end!!) && !alert.over(alert.end!! - 1))
    }

    @Test fun `only for the place, the weather and in force`() {
        assertNull(read(cap(info("pt", "x", "<polygon>-20,-50 -20,-49 -19,-49 -20,-50</polygon>"))))
        assertNotNull(read(cap(info("pt", "x", "<circle>-25.4,-49.3 20</circle>"))))
        assertNull(read(cap(info("pt", "x", "<circle>-24.4,-49.3 20</circle>"))))
        assertNotNull(read(cap(info("pt", "x", "<geocode><valueName>IBGE</valueName><value>4106902</value></geocode>"))))
        assertNull(read(cap(info("pt", "x", category = "Geo"))))
        assertNull(read(cap(info("pt", "x", urgency = "Past"))))
        assertNull(read(cap(info("pt", "x"), type = "Cancel")))
        assertNull(read(cap(info("pt", "x"), status = "Test")))
    }

    @Test fun `prefixed and wrapped ones are read, dangerous ones are not`() {
        val prefixed = cap(info("pt", "Vento")).replace(Regex("<(/?)([a-zA-Z])"), "<$1cap:$2").replace("xmlns=", "xmlns:cap=")
        assertEquals("Vento", read(prefixed)!!.title)
        val body = cap(info("pt", "Vento")).substringAfter("?>")
        assertEquals("Vento", read("<envelope>$body</envelope>")!!.title)
        assertFailsWith<BadAnswerException> { read("<!DOCTYPE a [<!ENTITY b SYSTEM \"file:///etc/passwd\">]><alert>&b;</alert>") }
        assertFailsWith<BadAnswerException> { read("<html>") }
        assertFailsWith<BadAnswerException> { read("<rss/>") }
    }

    @Test fun `ids are nothing but ids`() {
        assertEquals(listOf("0b5c1c1e-7a55-4a0b-9d5e-0a8a4a2d3f11"), Warnings.ids("""["0b5c1c1e-7a55-4a0b-9d5e-0a8a4a2d3f11","../../etc","0b5c1c1e-7a55-4a0b-9d5e-0a8a4a2d3f11"]"""))
        assertFailsWith<BadAnswerException> { Warnings.ids("{}") }
    }

    @Test fun `the same warning twice is one`() {
        val one = Alert("a", "Chuva", Severity.Minor, 1, 2)
        assertEquals(listOf("a", "c"), Warnings.merge(listOf(one, one.copy(id = "b"), one.copy(id = "c", end = 3))).map { it.id })
    }
}
