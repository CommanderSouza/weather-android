package local.weather.core

import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

object Feel {
    /** The apparent temperature after Steadman, as Australia's weather service counts it; for sources that do not tell it. */
    fun temperature(temp: Double, humidity: Double, wind: Double): Double {
        val vapour = humidity / 100 * 6.105 * exp(17.27 * temp / (237.7 + temp))
        return temp + 0.33 * vapour - 0.70 * wind - 4.0
    }

    /** The Beaufort number of a wind in m/s. */
    fun beaufort(wind: Double): Int = (wind / 0.836).pow(2.0 / 3).roundToInt().coerceIn(0, 12)
}

/**
 * The index of the air, 0 for the cleanest: the Plume index of 2023, with Breezy Weather's scale after the WHO for SO₂ and CO, as
 * worked out in its PollutantIndex.kt (LGPL-3.0). [limits] are where each level begins, in µg/m³.
 */
enum class Pollutant(val title: String, private vararg val limits: Int, val value: (Air) -> Double?) {
    Pm25("PM2.5", 0, 5, 15, 30, 60, 150, value = Air::pm25),
    Pm10("PM10", 0, 15, 45, 80, 160, 400, value = Air::pm10),
    Ozone("O₃", 0, 50, 100, 160, 240, 480, value = Air::o3),
    Nitrogen("NO₂", 0, 10, 25, 200, 400, 1000, value = Air::no2),
    Sulphur("SO₂", 0, 20, 40, 270, 500, 960, value = Air::so2),
    Carbon("CO", 0, 2_000, 4_000, 35_000, 100_000, 230_000, value = Air::co);

    fun index(air: Air): Int? {
        val amount = value(air)?.takeIf { it >= 0 } ?: return null
        val level = limits.indexOfLast { amount >= it }
        if (level == limits.lastIndex) return (amount * LEVELS.last() / limits.last()).roundToInt()
        return (LEVELS[level] + (amount - limits[level]) * (LEVELS[level + 1] - LEVELS[level]) / (limits[level + 1] - limits[level])).roundToInt()
    }

    companion object {
        /** Where excellent, fair, poor, unhealthy, very unhealthy and dangerous air begin. */
        val LEVELS = listOf(0, 20, 50, 100, 150, 250)
        fun level(index: Int): Int = LEVELS.indexOfLast { index >= it }.coerceAtLeast(0)
    }
}

/** The worst of the four that count, or null without any. */
val Air.index: Int? get() = listOf(Pollutant.Pm25, Pollutant.Pm10, Pollutant.Ozone, Pollutant.Nitrogen).mapNotNull { it.index(this) }.maxOrNull()
