package local.weather.core

/**
 * What the sky does. The number is the WMO's for the weather of the moment (code table 4677), as Open-Meteo uses it; the other
 * sources are translated into it. [icon] is the number that Escale has for its icons, and [grade] how much of it there is, to
 * find the middle of several.
 */
enum class Sky(val code: Int, val icon: Int, val kind: Kind, val grade: Int = 1) {
    Clear(0, 0, Kind.Dry), MostlyClear(1, 0, Kind.Dry), PartlyCloudy(2, 11, Kind.Dry), Cloudy(3, 1, Kind.Dry),
    Haze(5, 4, Kind.Fog), Squalls(18, 18, Kind.Dry),
    Fog(45, 5, Kind.Fog), RimeFog(48, 5, Kind.Fog),
    LightDrizzle(51, 3, Kind.Rain, 0), Drizzle(53, 3, Kind.Rain, 0), HeavyDrizzle(55, 3, Kind.Rain, 1),
    FreezingDrizzle(56, 13, Kind.Sleet, 0), HeavyFreezingDrizzle(57, 13, Kind.Sleet, 1),
    LightRain(61, 3, Kind.Rain, 1), Rain(63, 12, Kind.Rain, 2), HeavyRain(65, 20, Kind.Rain, 3),
    FreezingRain(66, 13, Kind.Sleet, 1), HeavyFreezingRain(67, 13, Kind.Sleet, 3),
    LightSleet(68, 13, Kind.Sleet, 1), Sleet(69, 13, Kind.Sleet, 2),
    LightSnow(71, 14, Kind.Snow, 1), Snow(73, 14, Kind.Snow, 2), HeavySnow(75, 14, Kind.Snow, 3), SnowGrains(77, 14, Kind.Snow, 0),
    LightShowers(80, 3, Kind.Rain, 1), Showers(81, 12, Kind.Rain, 2), HeavyShowers(82, 20, Kind.Rain, 3),
    SleetShowers(83, 13, Kind.Sleet, 1), HeavySleetShowers(84, 13, Kind.Sleet, 2),
    SnowShowers(85, 14, Kind.Snow, 1), HeavySnowShowers(86, 14, Kind.Snow, 3), Hail(89, 6, Kind.Sleet, 2),
    Thunderstorm(95, 17, Kind.Thunder, 1), ThunderstormHail(96, 17, Kind.Thunder, 2), HeavyThunderstormHail(99, 17, Kind.Thunder, 3);

    enum class Kind { Dry, Fog, Rain, Sleet, Snow, Thunder }

    val wet get() = kind != Kind.Dry && kind != Kind.Fog

    companion object {
        private val all = entries.associateBy { it.code }
        fun of(code: Int?): Sky? = all[code]

        /** One sky for several [hours], such as a day: what falls counts before what hangs there, as that is what one plans for. */
        fun over(hours: List<Hour>): Sky? {
            val known = hours.mapNotNull { hour -> of(hour.code)?.let { it to hour.span } }
            val all = known.sumOf { it.second }
            if (all == 0) return null
            fun share(some: List<Pair<Sky, Int>>) = some.sumOf { it.second }.toDouble() / all
            val storm = known.filter { it.first.kind == Kind.Thunder }
            if (storm.sumOf { it.second } >= 2 || share(storm) >= 0.15) return storm.middle()
            val wet = known.filter { it.first.wet }
            if (share(wet) >= 0.2 || wet.sumOf { it.second } >= 3) {
                val kind = wet.groupBy { it.first.kind }.maxBy { (_, some) -> some.sumOf { it.second } }.value
                return kind.middle()
            }
            val fog = known.filter { it.first.kind == Kind.Fog }
            if (share(fog) >= 0.4) return fog.middle()
            val dry = known.map { (sky, span) -> (when (sky) { Clear -> 0.0; MostlyClear -> 0.5; PartlyCloudy -> 1.0; else -> 2.0 }) to span }
            val clouds = dry.sumOf { it.first * it.second } / all
            return if (clouds < 0.3) Clear else if (clouds < 0.7) MostlyClear else if (clouds < 1.5) PartlyCloudy else Cloudy
        }

        private fun List<Pair<Sky, Int>>.middle(): Sky {
            val sorted = flatMap { (sky, span) -> List(span) { sky } }.sortedBy { it.grade }
            return sorted[sorted.size / 2]
        }
    }
}
