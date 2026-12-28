package local.weather.core

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class Degrees(val sign: String) {
    Celsius("°C"), Fahrenheit("°F");

    fun of(celsius: Double) = if (this == Celsius) celsius else celsius * 9 / 5 + 32
}

@Serializable
enum class Speed(val sign: String, private val factor: Double) {
    Kmh("km/h", 3.6), Ms("m/s", 1.0), Mph("mph", 2.236936), Knots("kn", 1.943844), Beaufort("Bft", 0.0);

    fun of(ms: Double): Double = if (this == Beaufort) Feel.beaufort(ms).toDouble() else ms * factor
}

@Serializable
enum class Fall(val sign: String, private val factor: Double, val digits: Int) {
    Mm("mm", 1.0, 1), Inch("in", 1 / 25.4, 2);

    fun of(mm: Double) = mm * factor
}

@Serializable
enum class Press(val sign: String, private val factor: Double, val digits: Int) {
    Hpa("hPa", 1.0, 0), Mmhg("mmHg", 0.750062, 0), Inhg("inHg", 0.02953, 2);

    fun of(hpa: Double) = hpa * factor
}

@Serializable
enum class Length(val sign: String, private val metres: Double) {
    Km("km", 1000.0), Miles("mi", 1609.344);

    fun of(m: Double) = m / metres
}

@Serializable
data class Units(val degrees: Degrees = Degrees.Celsius, val speed: Speed = Speed.Kmh, val fall: Fall = Fall.Mm, val press: Press = Press.Hpa, val length: Length = Length.Km) {
    companion object {
        /** What people of a [country] are used to. */
        fun of(country: String): Units = when (country) {
            "US", "LR" -> Units(Degrees.Fahrenheit, Speed.Mph, Fall.Inch, Press.Inhg, Length.Miles)
            "GB" -> Units(speed = Speed.Mph, length = Length.Miles)
            else -> Units()
        }
    }
}

/** The cards of the main screen, in the order they come in. Warnings are always on top and none of them. */
@Serializable
enum class Block { Rain, Hours, Days, Wind, Air, Uv, Humidity, Pressure, Visibility, Sun, Moon }

/** Everything the user chose. The first of [places] is the one that Escale and the notifications go by. */
@Serializable
data class Settings(
    val places: List<Place> = emptyList(),
    val source: Source = Source.OpenMeteo,
    /** Null for those of the phone's country. */
    val units: Units? = null,
    /** Between two looks in the background; 0 for none. */
    val hours: Int = 2,
    /** Whether the air and the warnings are asked for at all: each is one more site that learns the place. */
    val air: Boolean = true,
    val warnings: Boolean = true,
    /** Whether OpenStreetMap may be asked for the name of the phone's place, when Android has none. */
    val names: Boolean = true,
    val tellWarnings: Boolean = true,
    val tellRain: Boolean = false,
    /** When to tell about today and about tomorrow, in minutes of the day; null for never. */
    val today: Int? = null,
    val tomorrow: Int? = null,
    val blocks: List<Block> = Block.entries,
    val hidden: Set<Block> = emptySet(),
) {
    fun sourceOf(place: Place) = place.source ?: source

    /** The blocks in the user's order; those that a newer version brought come last. */
    val order: List<Block> get() = blocks.distinct() + (Block.entries - blocks.toSet())

    /** Puts [block] one [up] or down. */
    fun move(block: Block, up: Boolean): Settings = copy(blocks = order.moved(order.indexOf(block), up))
    fun move(place: Place, up: Boolean): Settings = copy(places = places.moved(places.indexOf(place), up))

    private fun <T> List<T>.moved(at: Int, up: Boolean): List<T> {
        val to = if (up) at - 1 else at + 1
        if (at !in indices || to !in indices) return this
        return toMutableList().apply { add(to, removeAt(at)) }
    }
}

/** A direction the wind comes from, as one of eight. */
fun octant(degrees: Double): Int = ((degrees % 360 + 360) % 360 / 45).roundToInt() % 8
