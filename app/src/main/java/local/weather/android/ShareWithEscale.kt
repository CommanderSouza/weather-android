package local.weather.android

import android.content.Context
import android.os.Bundle
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import local.escale.integration.EscaleProvider
import local.weather.core.HOUR
import local.weather.core.Place
import local.weather.core.Sky
import local.weather.core.Weather

/**
 * The forecast of the first place for Escale, whose own weather widget shows it, so that only one app asks for it: `forecast`.
 * Every list has one entry for each hour from the one before this on; NaN and -1 stand for what the source does not tell.
 * `ready` is false until there is a place with a forecast.
 */
class ShareWithEscale : EscaleProvider() {
    override fun answer(context: Context, method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != "forecast") return null
        Station.init(context)
        val state = runBlocking { withTimeoutOrNull(4000) { Station.ready() } } ?: return null
        val place = state.places.firstOrNull()
        // Escale may be the only one who looks: a forecast that got old is asked for now and told when it is here.
        if (place != null) Station.look(place.id)
        val weather = place?.let(state::weather) ?: return Bundle().apply { putBoolean("ready", false) }
        return bundle(context, place, weather, now())
    }

    companion object {
        internal fun bundle(context: Context, place: Place, weather: Weather, now: Long) = Bundle().apply {
            val forecast = weather.forecast
            val hours = forecast?.hours.orEmpty().filter { it.end > now - HOUR && it.temp != null }
            putBoolean("ready", hours.isNotEmpty())
            if (forecast == null || hours.isEmpty()) return@apply
            putString("place", place.title(context))
            putString("source", forecast.source.title)
            putString("link", forecast.source.link)
            putLong("taken", forecast.taken * 1000)
            val seen = hours.filter { it.end <= now } + weather.next(now, Int.MAX_VALUE).filter { it.temp != null }
            putLongArray("times", LongArray(seen.size) { seen[it].time * 1000 })
            putIntArray("icons", IntArray(seen.size) { Sky.of(seen[it].code)?.icon ?: -1 })
            putStringArray("conditions", Array(seen.size) { Sky.of(seen[it].code)?.let { sky -> context.getString(sky.text) }.orEmpty() })
            putBooleanArray("nights", BooleanArray(seen.size) { !seen[it].day })
            fun numbers(name: String, value: (Int) -> Double?) = putDoubleArray(name, DoubleArray(seen.size) { value(it) ?: Double.NaN })
            numbers("temperatures") { seen[it].temp } // °C
            numbers("rain") { i -> seen[i].rain?.div(seen[i].span) } // mm in an hour
            numbers("winds") { seen[it].wind } // m/s
            numbers("directions") { seen[it].from }
            numbers("pressures") { seen[it].pressure } // hPa
            numbers("uv") { seen[it].uv }
            putIntArray("chances", IntArray(seen.size) { seen[it].chance ?: -1 })
            putIntArray("humidities", IntArray(seen.size) { seen[it].humidity ?: -1 })
            putIntArray("clouds", IntArray(seen.size) { seen[it].clouds ?: -1 })
        }
    }
}
