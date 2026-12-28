package local.weather.android

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import local.weather.core.Degrees
import local.weather.core.Fall
import local.weather.core.Length
import local.weather.core.Press
import local.weather.core.Source
import local.weather.core.Speed
import local.weather.core.Units
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun SettingsScreen(state: State) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val settings = state.settings
    val units = state.units
    val show = rememberShow(units, ZoneId.systemDefault())
    var notifies by remember { mutableStateOf(News.allowed(context)) }
    var access by remember { mutableStateOf(Here.access(context)) }
    LifecycleResumeEffect(Unit) {
        notifies = News.allowed(context)
        access = Here.access(context)
        onPauseOrDispose {}
    }
    val follows = state.places.firstOrNull()?.here == true
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifies = it }
    val askAlways = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { access = Here.access(context) }
    fun tell(change: (local.weather.core.Settings) -> local.weather.core.Settings) {
        Station.change(change)
        if (!notifies) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    fun units(change: (Units) -> Units) = Station.change { it.copy(units = change(it.units ?: units)) }

    Page(stringResource(R.string.settings)) {
        Section(stringResource(R.string.forecast)) {
            row { ChoiceLine(stringResource(R.string.source), Source.entries, settings.source, { it.title }, R.drawable.sym_public) { source -> Station.change { it.copy(source = source) } } }
            row {
                ChoiceLine(stringResource(R.string.look_every), listOf(0, 1, 2, 3, 6, 12), settings.hours, { hours -> when (hours) { 0 -> stringResource(R.string.only_open); 1 -> stringResource(R.string.every_hour); else -> stringResource(R.string.every_hours, hours) } }, R.drawable.sym_schedule) { hours -> Station.change { it.copy(hours = hours) } }
            }
            if (follows && settings.hours > 0 && access != Here.Access.Always) row {
                Line(stringResource(R.string.follow_always), stringResource(R.string.follow_always_detail), R.drawable.sym_navigation, onClick = { askAlways.launch(if (access == Here.Access.None) Manifest.permission.ACCESS_COARSE_LOCATION else Manifest.permission.ACCESS_BACKGROUND_LOCATION) })
            }
            row { Line(stringResource(R.string.sites), stringResource(R.string.sites_detail), R.drawable.sym_visibility, onClick = { nav.go(Screen.Sites) }) }
        }
        Section(stringResource(R.string.notifications)) {
            if (!notifies) row {
                Line(stringResource(R.string.notifications_off), stringResource(R.string.notifications_off_detail), R.drawable.sym_notifications, wrong = true, onClick = { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) })
            }
            row { SwitchLine(stringResource(R.string.warnings), stringResource(R.string.tell_warnings_detail), settings.tellWarnings && settings.warnings, R.drawable.sym_warning, settings.warnings) { on -> if (on) tell { it.copy(tellWarnings = true) } else Station.change { it.copy(tellWarnings = false) } } }
            row {
                SwitchLine(stringResource(R.string.rain_soon), stringResource(if (settings.sourceOf(state.places.firstOrNull() ?: local.weather.core.Place.Here) == Source.OpenMeteo) R.string.tell_rain_detail else R.string.tell_rain_not), settings.tellRain, R.drawable.sym_rainy) { on ->
                    if (on) tell { it.copy(tellRain = true) } else Station.change { it.copy(tellRain = false) }
                }
            }
            row { TimeLine(stringResource(R.string.today), settings.today, 7 * 60, show) { minute -> if (minute != null) tell { it.copy(today = minute) } else Station.change { it.copy(today = null) } } }
            row { TimeLine(stringResource(R.string.tomorrow), settings.tomorrow, 20 * 60, show) { minute -> if (minute != null) tell { it.copy(tomorrow = minute) } else Station.change { it.copy(tomorrow = null) } } }
        }
        Section(stringResource(R.string.appearance)) {
            row { Line(stringResource(R.string.cards), stringResource(R.string.cards_detail), R.drawable.sym_tune, onClick = { nav.go(Screen.Blocks) }) }
        }
        Section(stringResource(R.string.units)) {
            row { ChoiceLine(stringResource(R.string.temperature), Degrees.entries, units.degrees, { it.sign }, R.drawable.sym_device_thermostat) { new -> units { it.copy(degrees = new) } } }
            row { ChoiceLine(stringResource(R.string.wind), Speed.entries, units.speed, { it.sign }, R.drawable.sym_air) { new -> units { it.copy(speed = new) } } }
            row { ChoiceLine(stringResource(R.string.rain), Fall.entries, units.fall, { it.sign }, R.drawable.sym_rainy) { new -> units { it.copy(fall = new) } } }
            row { ChoiceLine(stringResource(R.string.pressure), Press.entries, units.press, { it.sign }, R.drawable.sym_speed) { new -> units { it.copy(press = new) } } }
            row { ChoiceLine(stringResource(R.string.visibility), Length.entries, units.length, { it.sign }, R.drawable.sym_straighten) { new -> units { it.copy(length = new) } } }
        }
        val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
        Text(stringResource(R.string.about, version.orEmpty()), Modifier.padding(horizontal = 28.dp, vertical = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** News at a time of the day: the switch turns them on, and a tap on the row changes the time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeLine(title: String, minute: Int?, first: Int, show: Show, onChange: (Int?) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val time = minute?.let { show.time(LocalDate.now().atTime(LocalTime.ofSecondOfDay(it * 60L)).atZone(show.zone).toEpochSecond()) }
    Line(title, if (time == null) stringResource(R.string.never) else stringResource(R.string.about_at, time), R.drawable.sym_today, onClick = { choosing = true }) { Switch(minute != null, { on -> onChange(if (on) first else null) }) }
    if (choosing) {
        val picker = rememberTimePickerState((minute ?: first) / 60, (minute ?: first) % 60)
        AlertDialog(
            { choosing = false }, title = { Text(title) }, text = { TimePicker(picker) },
            confirmButton = { TextButton({ choosing = false; onChange(picker.hour * 60 + picker.minute) }) { Text(stringResource(R.string.save)) } },
            dismissButton = { TextButton({ choosing = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Which cards the main screen has, and in which order. */
@Composable
fun BlocksScreen(state: State) = Page(stringResource(R.string.cards)) {
    val order = state.settings.order
    Section {
        order.forEachIndexed { i, block ->
            row {
                val shown = block !in state.settings.hidden
                val name = stringResource(block.title)
                Line(name, if (block == local.weather.core.Block.Rain) stringResource(R.string.rain_card_detail) else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SymButton(R.drawable.sym_arrow_upward, stringResource(R.string.move_up), i > 0) { Station.change { it.move(block, up = true) } }
                        SymButton(R.drawable.sym_arrow_downward, stringResource(R.string.move_down), i < order.lastIndex) { Station.change { it.move(block, up = false) } }
                        Switch(shown, { on -> Station.change { it.copy(hidden = if (on) it.hidden - block else it.hidden + block) } }, Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

/** Who is asked for what, and what each of them learns. */
@Composable
fun SitesScreen(state: State) = Page(stringResource(R.string.sites)) {
    val settings = state.settings
    Text(stringResource(R.string.sites_text), Modifier.padding(horizontal = 28.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Section(stringResource(R.string.sites_always)) {
        row { Line(stringResource(R.string.forecast), stringResource(R.string.site_forecast, (state.places.map(settings::sourceOf).ifEmpty { listOf(settings.source) }).distinct().joinToString(", ") { it.title }), R.drawable.sym_cloud) }
        row { Line(stringResource(R.string.site_search), stringResource(R.string.site_search_detail), R.drawable.sym_search) }
        row { Line("Escale", stringResource(R.string.site_escale), R.drawable.sym_share) }
    }
    Section(stringResource(R.string.sites_choice)) {
        row { SwitchLine(stringResource(R.string.air), stringResource(R.string.site_air), settings.air, R.drawable.sym_forest) { on -> Station.change { it.copy(air = on) } } }
        row { SwitchLine(stringResource(R.string.warnings), stringResource(R.string.site_warnings), settings.warnings, R.drawable.sym_warning) { on -> Station.change { it.copy(warnings = on) } } }
        row { SwitchLine(stringResource(R.string.site_names), stringResource(R.string.site_names_detail), settings.names, R.drawable.sym_location_on) { on -> Station.change { it.copy(names = on) } } }
    }
}
