package local.weather.core

/** A position that was typed, pasted or came in a `geo:` link, with a name if it has one. */
object Asked {
    private val pair = Regex("""\s*([+-]?\d{1,2}(?:\.\d+)?)\s*[,;\s]\s*([+-]?\d{1,3}(?:\.\d+)?)\s*(.*)""")

    fun coordinates(text: String): Place? {
        val (lat, lon, name) = pair.matchEntire(text)?.destructured ?: return null
        return place(lat.toDouble(), lon.toDouble(), name)
    }

    /** `geo:LAT,LON`, `geo:0,0?q=LAT,LON(Name)`, or the words of `geo:0,0?q=words` for a search. [link] is already decoded. */
    fun link(link: String): Pair<Place?, String?> {
        val rest = link.removePrefix("geo:")
        val query = rest.substringAfter("?", "").split('&').firstOrNull { it.startsWith("q=") }?.removePrefix("q=")?.trim().orEmpty()
        if (query.isNotEmpty()) {
            val named = Regex("""([^()]*)\((.*)\)""").matchEntire(query)
            val found = coordinates(named?.groupValues?.get(1) ?: query)
            return if (found != null) found.copy(name = named?.groupValues?.get(2)?.trim().orEmpty().ifEmpty { found.name }) to null else null to query
        }
        return coordinates(rest.substringBefore('?').substringBefore(';')) to null
    }

    private fun place(lat: Double, lon: Double, name: String): Place? {
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return Place(placeId(lat, lon), name.trim().ifEmpty { "${coordinate(lat)}, ${coordinate(lon)}" }, "", lat, lon)
    }
}
