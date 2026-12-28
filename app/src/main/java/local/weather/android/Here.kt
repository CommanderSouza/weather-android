package local.weather.android

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import local.weather.core.BadAnswerException
import local.weather.core.coordinate
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume

/** Where the phone is, through Android alone: no Google Play services. */
object Here {
    enum class Access { None, WhileOpen, Always }

    fun access(context: Context): Access = when {
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED -> Access.None
        context.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED -> Access.WhileOpen
        else -> Access.Always
    }

    fun isOn(context: Context) = context.getSystemService(LocationManager::class.java).isLocationEnabled

    /** A position not older than half an hour, or else the first that any of Android's ways finds within 25 s. */
    @SuppressLint("MissingPermission")
    suspend fun find(context: Context): Location? {
        if (access(context) == Access.None) return null
        val manager = context.getSystemService(LocationManager::class.java)
        if (!manager.isLocationEnabled) return null
        val ways = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).filter { it in manager.allProviders && manager.isProviderEnabled(it) }
        if (ways.isEmpty()) return null
        return try {
            ways.mapNotNull { way -> runCatching { manager.getLastKnownLocation(way) }.getOrNull() }.maxByOrNull { it.elapsedRealtimeNanos }?.takeIf { age(it) < 30 * 60_000 } ?: ask(context, manager, ways)
        } catch (e: SecurityException) {
            null // taken away a moment ago, or not given for the background
        }
    }

    private fun age(location: Location) = SystemClock.elapsedRealtime() - location.elapsedRealtimeNanos / 1_000_000

    @SuppressLint("MissingPermission")
    private suspend fun ask(context: Context, manager: LocationManager, ways: List<String>): Location? {
        val found = Channel<Location?>(ways.size)
        val stop = CancellationSignal()
        try {
            for (way in ways) try {
                manager.getCurrentLocation(way, stop, context.mainExecutor) { found.trySend(it) }
            } catch (e: SecurityException) {
                found.trySend(null) // some phones keep GPS for apps that may know the exact place
            }
            return withTimeoutOrNull(25_000) {
                var open = ways.size
                while (open-- > 0) found.receive()?.let { return@withTimeoutOrNull it }
                null
            }
        } finally {
            stop.cancel()
        }
    }

    /** The name of a town and its region. Android's own service is asked first, and OpenStreetMap if [online] allows it. */
    suspend fun name(context: Context, http: Web, lat: Double, lon: Double, online: Boolean): Pair<String, String>? {
        val near = coordinate(lat).toDouble() to coordinate(lon).toDouble()
        val address = if (Geocoder.isPresent()) withTimeoutOrNull(8000) {
            suspendCancellableCoroutine<Address?> { next ->
                Geocoder(context).getFromLocation(near.first, near.second, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) = next.resume(addresses.firstOrNull())
                    override fun onError(message: String?) = next.resume(null)
                })
            }
        } else null
        val town = address?.run { locality ?: subAdminArea ?: adminArea }
        if (town != null) return town to region(town, address.adminArea, address.countryName)
        if (!online) return null
        return try {
            read(http.get("https://nominatim.openstreetmap.org/reverse?lat=${coordinate(lat)}&lon=${coordinate(lon)}&zoom=10&layer=address&format=jsonv2&accept-language=${Locale.getDefault().toLanguageTag()}"))
        } catch (e: IOException) {
            null // the place goes without a name
        }
    }

    internal fun read(answer: String): Pair<String, String>? {
        val address = try {
            JSONObject(answer).optJSONObject("address") ?: return null
        } catch (e: JSONException) {
            throw BadAnswerException("Not JSON", e)
        }
        fun first(vararg names: String) = names.firstNotNullOfOrNull { name -> address.optString(name).ifEmpty { null } }
        val town = first("city", "town", "village", "municipality", "hamlet", "county", "state") ?: return null
        return town to region(town, first("state", "region"), first("country"))
    }

    private fun region(town: String, vararg around: String?) = around.filter { !it.isNullOrEmpty() && it != town }.joinToString(", ")
}
