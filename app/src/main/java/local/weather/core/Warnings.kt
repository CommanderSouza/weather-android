package local.weather.core

import kotlinx.serialization.json.JsonArray
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Official warnings from the FOSS Public Alert Server, which gathers them from the weather services of the world (INMET is Brazil's).
 * They are written in the Common Alerting Protocol 1.2. How to ask was learned from Breezy Weather.
 */
object Warnings {
    /** Those whose area comes near the place; which really cover it is found out here. */
    fun listUrl(lat: Double, lon: Double): String {
        val y = coordinate(lat).toDouble()
        val x = coordinate(lon).toDouble()
        fun edge(degrees: Double) = String.format(Locale.ROOT, "%.3f", degrees)
        return "https://alerts.kde.org/alert/area?min_lat=${edge(y - 0.005)}&max_lat=${edge(y + 0.005)}&min_lon=${edge(x - 0.005)}&max_lon=${edge(x + 0.005)}"
    }

    fun alertUrl(id: String) = "https://alerts.kde.org/alert/$id"

    fun ids(answer: String): List<String> {
        val list = try {
            json.parseToJsonElement(answer) as? JsonArray
        } catch (e: IllegalArgumentException) {
            throw BadAnswerException("Not JSON", e)
        } ?: throw BadAnswerException("Not a list")
        // They become part of an address, so nothing else may be in them
        return list.mapNotNull { it.text }.filter { Regex("[A-Za-z0-9-]{8,64}").matches(it) }.distinct()
    }

    /**
     * Reads one warning in [language] if it has that, or else in English or its first. Null if it is not about the weather, was
     * taken back or is not for the place.
     */
    fun read(cap: String, id: String, lat: Double, lon: Double, language: String): Alert? {
        val alert = parse(cap)
        if (alert.value("msgType") in setOf("Cancel", "Ack", "Error") || alert.value("status").let { it.isNotEmpty() && it != "Actual" }) return null
        val infos = alert.all("info").filter { info -> info.all("category").any { it.textContent.trim() == "Met" } && info.value("urgency") != "Past" }
            .filter { covers(it, lat, lon) }
        fun speaking(tongue: String) = infos.firstOrNull { it.value("language").substringBefore('-').equals(tongue, ignoreCase = true) }
        val info = speaking(language.substringBefore('-')) ?: speaking("en") ?: infos.firstOrNull() ?: return null
        return Alert(
            id, info.value("event").ifEmpty { info.value("headline") }.ifEmpty { return null },
            Severity.entries.firstOrNull { it.name == info.value("severity") } ?: Severity.Unknown,
            time(info.value("onset")) ?: time(info.value("effective")) ?: time(alert.value("sent")), time(info.value("expires")),
            info.value("description"), info.value("instruction"), info.value("senderName"), info.value("web").takeIf { it.startsWith("https://") }.orEmpty(),
        )
    }

    /** The same warning can come twice, once in each of its updates. */
    fun merge(alerts: List<Alert>): List<Alert> = alerts.groupBy { listOf(it.title.lowercase(), it.severity, it.start, it.end, it.sender) }.map { it.value.first() }

    private fun covers(info: Element, lat: Double, lon: Double): Boolean {
        val shapes = info.all("area").flatMap { it.all("polygon") + it.all("circle") }
        // Named by a code alone: the server found it by the code, so take its word
        if (shapes.isEmpty()) return true
        return shapes.any { shape ->
            val points = shape.textContent.trim().split(Regex("\\s+"))
            if (shape.localName == "circle") {
                val centre = point(points[0])
                val radius = points.getOrNull(1)?.toDoubleOrNull()
                centre != null && radius != null && distance(centre.first, centre.second, lat, lon) <= radius
            } else inside(points.mapNotNull(::point), lat, lon)
        }
    }

    private fun point(text: String): Pair<Double, Double>? {
        val (lat, lon) = text.split(',').map { it.toDoubleOrNull() }.takeIf { it.size == 2 } ?: return null
        return if (lat != null && lon != null) lat to lon else null
    }

    /** Whether a point is in a polygon: a line from it crosses the border an odd number of times. */
    internal fun inside(polygon: List<Pair<Double, Double>>, lat: Double, lon: Double): Boolean {
        var inside = false
        for (i in polygon.indices) {
            val (y1, x1) = polygon[i]
            val (y2, x2) = polygon[(i + 1) % polygon.size]
            if (y1 > lat != y2 > lat && lon < (x2 - x1) * (lat - y1) / (y2 - y1) + x1) inside = !inside
        }
        return inside
    }

    /** In km, along the ground. */
    fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        fun rad(degrees: Double) = degrees * PI / 180
        val a = sin(rad(lat2 - lat1) / 2).pow(2) + cos(rad(lat1)) * cos(rad(lat2)) * sin(rad(lon2 - lon1) / 2).pow(2)
        return 2 * 6371 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /** Whether a forecast for one of two positions still says something about the other. */
    fun near(lat1: Double, lon1: Double, lat2: Double, lon2: Double) = distance(lat1, lon1, lat2, lon2) < 10

    private fun time(text: String): Long? = try {
        OffsetDateTime.parse(text).toEpochSecond()
    } catch (e: DateTimeParseException) {
        null
    }

    private fun parse(cap: String): Element {
        // A warning has no document type; one that brings its own could make the reader open files or grow without end.
        if ("<!DOCTYPE" in cap || "<!ENTITY" in cap) throw BadAnswerException("Not a warning")
        val root = try {
            DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().apply { setErrorHandler(DefaultHandler()) }.parse(InputSource(StringReader(cap))).documentElement
        } catch (e: SAXException) {
            throw BadAnswerException("Not XML", e)
        }
        // Some services sign the warning, and wrap it for that
        return (if (root.localName == "alert") root else root.getElementsByTagNameNS("*", "alert").item(0) as? Element) ?: throw BadAnswerException("Not a warning")
    }

    private fun Element.all(name: String): List<Element> = generateSequence(firstChild, Node::getNextSibling).filterIsInstance<Element>().filter { it.localName == name }.toList()
    private fun Element.value(name: String) = all(name).firstOrNull()?.textContent?.trim().orEmpty()
}
