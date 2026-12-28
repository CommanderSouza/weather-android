package local.weather.android

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import local.weather.core.Alert
import local.weather.core.Block
import local.weather.core.Day
import local.weather.core.HOUR
import local.weather.core.Hour
import local.weather.core.Place
import local.weather.core.Rain
import local.weather.core.Severity
import local.weather.core.Sky
import local.weather.core.Weather
import local.weather.core.days
import java.time.LocalDate
import java.time.Instant
import kotlin.math.abs

/** The places side by side, one at a time. */
@Composable
fun MainScreen(state: State, now: Long) {
    val nav = LocalNav.current
    val places = state.places
    val pager = rememberPagerState { places.size }
    // The pager follows the choice, and the choice follows the finger
    LaunchedEffect(nav.place, places.map { it.id }) {
        val at = places.indexOfFirst { it.id == nav.place }.coerceAtLeast(0)
        if (at != pager.currentPage) pager.scrollToPage(at)
    }
    LaunchedEffect(places) { snapshotFlow { pager.settledPage }.drop(1).collect { nav.place = places.getOrNull(it)?.id } }
    PlaceFrame(state, places[pager.currentPage.coerceIn(places.indices)], now) { padding ->
        HorizontalPager(pager, Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize(), key = { places.getOrNull(it)?.id ?: it }) { page ->
            places.getOrNull(page)?.let { PlacePage(state, it, now, padding.calculateBottomPadding().value.toInt()) }
        }
    }
}

/** The bar on top, whose title leads to the other places. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceFrame(state: State, place: Place, now: Long, content: @Composable (PaddingValues) -> Unit) {
    val nav = LocalNav.current
    val context = LocalContext.current
    var choosing by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    val show = rememberShow(state.units, place.clock)
    Scaffold(
        containerColor = ScreenColor,
        topBar = {
            TopAppBar(
                {
                    Box {
                        Column(Modifier.clickable(onClickLabel = stringResource(R.string.places)) { choosing = true }.heightIn(min = 48.dp).padding(end = 8.dp), Arrangement.Center) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (place.here) Sym(R.drawable.sym_navigation, null, Modifier.padding(end = 6.dp).size(18.dp), MaterialTheme.colorScheme.primary)
                                Text(place.title(context), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Sym(R.drawable.sym_expand_more, null, Modifier.padding(start = 4.dp))
                            }
                            val taken = state.weather(place)?.forecast?.taken
                            Text(
                                if (place.id in state.asking) stringResource(R.string.asking) else if (taken == null) stringResource(R.string.not_yet) else stringResource(R.string.updated, if (now - taken < 12 * HOUR) show.time(taken) else show.dayAndTime(taken)),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            )
                        }
                        DropdownMenu(choosing, { choosing = false }, shape = MaterialTheme.shapes.medium) {
                            for (other in state.places) {
                                val hour = state.weather(other)?.at(now)
                                DropdownMenuItem(
                                    { Text(other.title(context), maxLines = 1, overflow = TextOverflow.Ellipsis) }, { choosing = false; nav.place = other.id },
                                    leadingIcon = { SkyIcon(Sky.of(hour?.code), hour?.day != false, 24.dp) }, trailingIcon = { Text(hour?.temp?.let(show::degrees).orEmpty(), style = MaterialTheme.typography.bodyLarge) },
                                )
                            }
                            DropdownMenuItem({ Text(stringResource(R.string.search_places)) }, { choosing = false; nav.go(Screen.Places) }, leadingIcon = { Sym(R.drawable.sym_search) })
                        }
                    }
                },
                colors = barColors(),
                actions = {
                    Box {
                        SymButton(R.drawable.sym_more_vert, stringResource(R.string.more)) { open = true }
                        DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
                            DropdownMenuItem({ Text(stringResource(R.string.refresh)) }, { open = false; Station.look(place.id, now = true) }, leadingIcon = { Sym(R.drawable.sym_refresh) })
                            DropdownMenuItem({ Text(stringResource(R.string.places)) }, { open = false; nav.go(Screen.Places) }, leadingIcon = { Sym(R.drawable.sym_location_on) })
                            DropdownMenuItem({ Text(stringResource(R.string.settings)) }, { open = false; nav.go(Screen.Settings) }, leadingIcon = { Sym(R.drawable.sym_settings) })
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(nav.snack) }, content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacePage(state: State, place: Place, now: Long, bottom: Int = 0) {
    val nav = LocalNav.current
    val weather = state.weather(place)
    val troubles = state.troubles[place.id].orEmpty()
    CompositionLocalProvider(LocalShow provides rememberShow(state.units, place.clock)) {
        // The sites are asked by themselves too, so the ring shows only for the user's own pull
        var pulled by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val pull = {
            pulled = true
            scope.launch {
                Station.look(place.id, now = true).join()
                delay(300) // where nothing was old, the ring would go before it is seen
                pulled = false
            }
        }
        PullToRefreshBox(pulled, { pull() }, Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = (bottom + 24).dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                troubles[Part.Position]?.let { trouble -> item("position") { PositionBanner(trouble) } }
                val hour = weather?.at(now)
                if (weather?.forecast == null || hour == null) {
                    item("nothing") { Nothing(place, troubles[Part.Forecast].takeIf { place.id !in state.asking }, place.id in state.asking) }
                    return@LazyColumn
                }
                troubles[Part.Forecast]?.let { trouble -> item("old") { Banner("${stringResource(trouble.text)} ${stringResource(R.string.old_forecast, LocalShow.current.dayAndTime(weather.forecast.taken))}", R.drawable.sym_error, onClick = { Station.look(place.id, now = true) }) } }
                troubles[Part.Warnings]?.takeIf { weather.alerts == null || now - weather.alerts.taken > 3 * HOUR }?.let { trouble -> item("warnings") { Banner("${stringResource(R.string.no_warnings_known)} ${stringResource(trouble.text)}", R.drawable.sym_warning) } }
                val days = weather.forecast.days(place.clock)
                val today = Instant.ofEpochSecond(now).atZone(place.clock).toLocalDate()
                item("now") { NowCard(hour, days, today) }
                val alerts = weather.alertsAt(now)
                if (alerts.isNotEmpty()) item("alerts") { Alerts(alerts) { nav.go(Screen.Warning(place.id, it.id)) } }
                val cards = state.settings.order.filter { it !in state.settings.hidden }
                // Small cards stand in pairs, wide ones alone
                var pair: Block? = null
                fun small(block: Block) = item(block.name) { SmallRow(listOf(block), weather, place, days, hour, today, now) }
                for (block in cards) {
                    if (block == Block.Rain || block == Block.Hours || block == Block.Days) {
                        pair?.let(::small)
                        pair = null
                        when (block) {
                            Block.Rain -> Rain.ahead(weather.forecast.slots, now)?.let { rain -> item(block.name) { RainCard(rain, weather, now) } }
                            Block.Hours -> item(block.name) { HoursCard(weather, now) }
                            else -> item(block.name) { DaysCard(days.filter { it.date >= today }, today) { nav.go(Screen.OneDay(place.id, it.date)) } }
                        }
                    } else if (hasSmall(block, weather, hour, now)) {
                        val first = pair
                        if (first == null) pair = block else {
                            pair = null
                            item(first.name) { SmallRow(listOf(first, block), weather, place, days, hour, today, now) }
                        }
                    }
                }
                pair?.let(::small)
                item("sources") { Credits(weather) }
            }
        }
    }
}

/** Says why the phone was not found, and leads to where that can be changed. */
@Composable
private fun PositionBanner(trouble: Trouble) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { given ->
        if (given) Station.look(Place.Here.id, now = true)
        // Android does not ask a third time; its settings always work
        else context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
    Banner(stringResource(trouble.text), R.drawable.sym_location_on, onClick = when (trouble) {
        Trouble.NoPermission -> ({ ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) })
        Trouble.LocationOff -> ({ context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) })
        else -> ({ Station.look(Place.Here.id, now = true) })
    })
}

@Composable
private fun Nothing(place: Place, trouble: Trouble?, asking: Boolean) {
    val text = when {
        asking -> stringResource(R.string.asking)
        trouble != null -> stringResource(trouble.text)
        !place.known -> stringResource(R.string.no_position)
        else -> stringResource(R.string.not_yet)
    }
    Empty(if (trouble != null) R.drawable.sym_error else R.drawable.sym_cloud, text) { if (!asking) Act(stringResource(R.string.again), R.drawable.sym_refresh) { Station.look(place.id, now = true) } }
}

/** A card of the main screen; without [title] it is all content. */
@Composable
fun Card(title: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) =
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceBright) {
        Column(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier) {
            if (title != null) Text(title, Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
            content()
        }
    }

@Composable
private fun NowCard(hour: Hour, days: List<Day>, today: LocalDate) {
    val show = LocalShow.current
    val day = days.firstOrNull { it.date == today }
    val before = days.firstOrNull { it.date == today.minusDays(1) }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Card {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(hour.temp?.let(show::degrees) ?: "–", style = MaterialTheme.typography.displayLarge)
                Sky.of(hour.code)?.let { Text(stringResource(it.text), style = MaterialTheme.typography.titleMedium) }
                hour.feels?.let { Text(stringResource(R.string.feels, show.degrees(it)), style = MaterialTheme.typography.bodyMedium, color = quiet) }
                if (day?.high != null && day.low != null) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Sym(R.drawable.sym_arrow_upward, stringResource(R.string.highest), Modifier.size(16.dp), quiet)
                    Text(show.degrees(day.high), Modifier.padding(start = 2.dp, end = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    Sym(R.drawable.sym_arrow_downward, stringResource(R.string.lowest), Modifier.size(16.dp), quiet)
                    Text(show.degrees(day.low), Modifier.padding(start = 2.dp), style = MaterialTheme.typography.bodyLarge)
                }
                // Yesterday is only whole where the source reaches back that far
                if (day?.high != null && before?.high != null && before.covered >= 24) {
                    val more = day.high - before.high
                    Text(
                        if (abs(more) < 1) stringResource(R.string.like_yesterday) else stringResource(if (more > 0) R.string.warmer else R.string.colder, show.difference(more)),
                        Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = quiet,
                    )
                }
            }
            SkyIcon(Sky.of(hour.code), hour.day, 112.dp, Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun Alerts(alerts: List<Alert>, onOpen: (Alert) -> Unit) {
    val show = LocalShow.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        alerts.forEachIndexed { i, alert ->
            val bad = alert.severity >= Severity.Severe
            Surface(Modifier.fillMaxWidth(), groupShape(i, alerts.size), if (bad) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer) {
                Row(Modifier.clickable { onOpen(alert) }.heightIn(min = 56.dp).padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Sym(R.drawable.sym_warning)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(alert.title, style = MaterialTheme.typography.titleMedium)
                        val period = show.period(alert.start, alert.end)
                        if (period.isNotEmpty()) Text(period, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun RainCard(rain: Rain, weather: Weather, now: Long) {
    val show = LocalShow.current
    Card(stringResource(R.string.rain_soon)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text(
                when (rain) {
                    is Rain.Starts -> rain.until?.let { stringResource(R.string.rain_from_until, show.time(rain.at), show.time(it)) } ?: stringResource(R.string.rain_from, show.time(rain.at))
                    is Rain.Stops -> stringResource(R.string.rain_until, show.time(rain.at))
                    Rain.Lasts -> stringResource(R.string.rain_lasts)
                },
                Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.titleMedium,
            )
            RainChart(weather.forecast!!.slots, now)
        }
    }
}

@Composable
private fun HoursCard(weather: Weather, now: Long) {
    val hours = weather.next(now)
    val measures = measures(hours, weather::airAt)
    var chosen by rememberSaveable { mutableStateOf(Measure.Temperature) }
    val measure = chosen.takeIf { it in measures } ?: measures.firstOrNull() ?: return
    val scroll = rememberScrollState()
    Card(stringResource(R.string.next_hours)) {
        MeasureChips(measures, measure) { chosen = it }
        HourChart(hours, weather::airAt, measure, now, Modifier.padding(top = 4.dp, bottom = 16.dp), scroll)
    }
}

@Composable
private fun MeasureChips(measures: List<Measure>, chosen: Measure, onChoose: (Measure) -> Unit) {
    val show = LocalShow.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
        for (measure in measures) {
            val unit = measure.unit(show)
            FilterChip(measure == chosen, { onChoose(measure) }, { Text(if (measure == chosen && unit.isNotEmpty()) "${stringResource(measure.title)} · $unit" else stringResource(measure.title)) }, shape = MaterialTheme.shapes.small, leadingIcon = { Sym(measure.icon, null, Modifier.size(18.dp)) })
        }
    }
}

@Composable
private fun DaysCard(days: List<Day>, today: LocalDate, onOpen: (Day) -> Unit) {
    val show = LocalShow.current
    val lowest = days.mapNotNull { it.low }.minOrNull() ?: return
    val highest = days.mapNotNull { it.high }.maxOrNull() ?: return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.next_days), Modifier.padding(start = 16.dp, top = 8.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
        days.forEachIndexed { i, day ->
            Surface(Modifier.fillMaxWidth(), groupShape(i, days.size), MaterialTheme.colorScheme.surfaceBright) {
                Row(Modifier.clickable { onOpen(day) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(dayName(day.date, today, show), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val rain = joined(day.chance?.takeIf { it >= 10 }?.let(show::percent), day.rain?.takeIf { it >= 0.5 }?.let(show::fall))
                        if (rain.isNotEmpty()) Text(rain, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary, maxLines = 1)
                    }
                    SkyIcon(day.sky, true, 32.dp, Modifier.padding(horizontal = 12.dp))
                    Text(day.low?.let(show::degrees).orEmpty(), Modifier.width(44.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1)
                    if (day.low != null && day.high != null) RangeBar(day.low, day.high, lowest, highest, Modifier.padding(horizontal = 10.dp).width(72.dp))
                    Text(day.high?.let(show::degrees).orEmpty(), Modifier.width(44.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun dayName(date: LocalDate, today: LocalDate, show: Show): String = when (date) {
    today -> stringResource(R.string.today)
    today.plusDays(1) -> stringResource(R.string.tomorrow)
    else -> show.shortDay(date)
}

/** Whose work this is: their licences ask for it, and a tap leads to them. */
@Composable
private fun Credits(weather: Weather) {
    val context = LocalContext.current
    val forecast = weather.forecast ?: return
    fun open(link: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
    Column(Modifier.padding(horizontal = 4.dp)) {
        val style = MaterialTheme.typography.bodySmall
        val color: Color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(stringResource(R.string.credit_forecast, forecast.source.title), Modifier.clickable { open(forecast.source.link) }.padding(12.dp, 4.dp), color, style = style)
        if (!weather.air?.hours.isNullOrEmpty()) Text(stringResource(R.string.credit_air), Modifier.clickable { open("https://open-meteo.com/en/docs/air-quality-api") }.padding(12.dp, 4.dp), color, style = style)
        if (weather.alerts != null) Text(stringResource(R.string.credit_warnings), Modifier.clickable { open("https://alerts.kde.org/") }.padding(12.dp, 4.dp), color, style = style)
    }
}
