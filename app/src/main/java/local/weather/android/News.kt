package local.weather.android

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import local.weather.core.Alert
import local.weather.core.Day
import local.weather.core.HOUR
import local.weather.core.Place
import local.weather.core.Rain
import local.weather.core.Settings
import local.weather.core.Severity
import local.weather.core.Weather
import local.weather.core.days
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Everything that the app says without being open: official warnings, rain that is near, and today's or tomorrow's weather. */
object News {
    private enum class Channel(val title: Int, val importance: Int) {
        Warnings(R.string.warnings, NotificationManager.IMPORTANCE_HIGH),
        Rain(R.string.rain_soon, NotificationManager.IMPORTANCE_DEFAULT),
        Days(R.string.days_news, NotificationManager.IMPORTANCE_LOW),
    }

    private const val RAIN = 1
    private const val DAY = 2
    private const val WARNING = "warning"

    fun allowed(context: Context) = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Tells what is new since the last time. */
    fun afterLook(context: Context, state: State, place: Place, weather: Weather, now: Long) {
        val told = context.getSharedPreferences("told", Context.MODE_PRIVATE)
        val show = Show(context, state.units, place.clock)
        val alerts = if (state.settings.tellWarnings) weather.alertsAt(now) else emptyList()
        val known = told.getStringSet("warnings", null).orEmpty()
        val manager = context.getSystemService(NotificationManager::class.java)
        for (shown in manager.activeNotifications) if (shown.tag == WARNING && alerts.none { key(it).hashCode() == shown.id }) manager.cancel(WARNING, shown.id)
        for (alert in alerts) if (key(alert) !in known && alert.severity != Severity.Minor) {
            val text = listOf(show.period(alert.start, alert.end), alert.text).filter { it.isNotEmpty() }.joinToString("\n")
            show(context, Channel.Warnings, WARNING, key(alert).hashCode(), "${alert.title} · ${place.title(context)}", text, R.drawable.sym_warning, Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_WARNING).putExtra("id", alert.id))
        }
        // One that is not told because it is minor counts as known too: only getting worse makes it new
        told.edit().putStringSet("warnings", alerts.mapTo(HashSet(), ::key)).apply()

        val rain = if (state.settings.tellRain) Rain.ahead(weather.forecast?.slots.orEmpty(), now) as? Rain.Starts else null
        if (rain == null) return manager.cancel(null, RAIN)
        if (now - told.getLong("rain", 0) < 3 * HOUR) return
        val text = rain.until?.let { context.getString(R.string.rain_from_until, show.time(rain.at), show.time(it)) } ?: context.getString(R.string.rain_from, show.time(rain.at))
        if (show(context, Channel.Rain, null, RAIN, text, place.title(context), R.drawable.sym_rainy)) told.edit().putLong("rain", now).apply()
    }

    private fun key(alert: Alert) = "${alert.title}|${alert.severity}|${alert.start}|${alert.sender}"

    fun day(context: Context, state: State, place: Place, weather: Weather, tomorrow: Boolean) {
        val date = LocalDate.now(place.clock).plusDays(if (tomorrow) 1 else 0)
        val day = weather.forecast?.days(place.clock)?.firstOrNull { it.date == date } ?: return
        val show = Show(context, state.units, place.clock)
        val title = context.getString(if (tomorrow) R.string.tomorrow_in else R.string.today_in, place.title(context))
        show(context, Channel.Days, null, DAY, title, summary(context, show, day), R.drawable.sym_cloud)
    }

    /** "Light rain, 17° to 26°, 60 % chance of rain, 4 mm." */
    internal fun summary(context: Context, show: Show, day: Day): String = listOfNotNull(
        day.sky?.let { context.getString(it.text) },
        if (day.low != null && day.high != null) context.getString(R.string.from_to, show.degrees(day.low), show.degrees(day.high)) else null,
        day.chance?.takeIf { it >= 20 }?.let { context.getString(R.string.chance_of_rain, show.percent(it)) },
        day.rain?.takeIf { it >= 0.5 }?.let(show::fall),
    ).joinToString(", ")

    private fun show(
        context: Context, channel: Channel, tag: String?, id: Int, title: String, text: String, icon: Int,
        open: Intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN),
    ): Boolean {
        if (!allowed(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(channel.name, context.getString(channel.title), channel.importance))
        val tap = PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(
            tag, id, Notification.Builder(context, channel.name).setSmallIcon(icon).setContentTitle(title).setContentText(text.substringBefore('\n'))
                .setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(tap).setAutoCancel(true).build(),
        )
        return true
    }
}

/** Tells about today and about tomorrow at the times that the user chose. */
class DayNews : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                Station.init(context)
                val state = Station.ready()
                plan(context.applicationContext, state.settings)
                if (intent.action != TODAY && intent.action != TOMORROW) return@launch
                // A look may take longer than Android lets this run; then the last forecast has to do.
                val found = withTimeoutOrNull(8000) { Station.lookAtFirst() } ?: Station.state.value.let { now -> now.places.firstOrNull()?.let { place -> now.weather(place)?.let { place to it } } }
                if (found != null) News.day(context, state, found.first, found.second, intent.action == TOMORROW)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val TODAY = "local.weather.action.TODAY"
        private const val TOMORROW = "local.weather.action.TOMORROW"

        fun plan(context: Context, settings: Settings) {
            plan(context, TODAY, settings.today)
            plan(context, TOMORROW, settings.tomorrow)
        }

        /** Not to the minute, so Android needs no permission for it. */
        private fun plan(context: Context, action: String, minute: Int?) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val tell = PendingIntent.getBroadcast(context, 0, Intent(context, DayNews::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)
            if (minute == null) return alarms.cancel(tell)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next(minute, ZonedDateTime.now()).toInstant().toEpochMilli(), tell)
        }

        internal fun next(minute: Int, now: ZonedDateTime): ZonedDateTime {
            val today = now.toLocalDate().atTime(LocalTime.ofSecondOfDay(minute * 60L)).atZone(now.zone)
            return if (today > now) today else now.toLocalDate().plusDays(1).atTime(LocalTime.ofSecondOfDay(minute * 60L)).atZone(now.zone)
        }
    }
}
