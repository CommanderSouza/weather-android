package local.weather.android

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import local.weather.core.Astro
import local.weather.core.Day
import local.weather.core.Place
import local.weather.core.Weather
import local.weather.core.days
import java.time.LocalDate
import java.time.Instant

/** One day after the other, each with everything known about its hours. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayScreen(state: State, id: String, date: LocalDate, now: Long) {
    val nav = LocalNav.current
    val place = state.places.firstOrNull { it.id == id }
    val weather = place?.let(state::weather)
    val today = place?.let { Instant.ofEpochSecond(now).atZone(it.clock).toLocalDate() }
    val days = remember(weather, today) { if (weather?.forecast == null) emptyList() else weather.forecast.days(place.clock).filter { it.date >= today } }
    if (place == null || weather == null || days.isEmpty()) return LaunchedEffect(Unit) { nav.back() }
    val pager = rememberPagerState(days.indexOfFirst { it.date == date }.coerceAtLeast(0)) { days.size }
    val show = rememberShow(state.units, place.clock)
    CompositionLocalProvider(LocalShow provides show) {
        Scaffold(
            containerColor = ScreenColor,
            topBar = {
                TopAppBar(
                    { Text(show.longDay(days[pager.currentPage.coerceIn(days.indices)].date), maxLines = 1) }, colors = barColors(),
                    navigationIcon = { SymButton(R.drawable.sym_arrow_back, stringResource(R.string.back), onClick = nav::back) },
                )
            },
        ) { padding ->
            HorizontalPager(pager, Modifier.padding(padding).fillMaxSize()) { page -> days.getOrNull(page)?.let { DayPage(place, weather, it, now) } }
        }
    }
}

@Composable
fun DayPage(place: Place, weather: Weather, day: Day, now: Long) {
    val show = LocalShow.current
    // One scroll for all charts, so that the same hours stand under each other. It begins in the morning, or now.
    val first = (day.hours.indexOfLast { it.time <= now }.takeIf { it in 0 until day.hours.lastIndex } ?: day.hours.indexOfFirst { it.day }).coerceAtLeast(0)
    val scroll = rememberScrollState(with(LocalDensity.current) { (hourWidth() * first).roundToPx() })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Card {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(joined(day.low?.let(show::degrees), day.high?.let(show::degrees)).replace(" · ", " – "), style = MaterialTheme.typography.headlineLarge)
                    day.sky?.let { Text(stringResource(it.text), style = MaterialTheme.typography.titleMedium) }
                    day.night?.let { Text(stringResource(R.string.at_night, stringResource(it.text).replaceFirstChar(Char::lowercase)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                SkyIcon(day.sky, true, 80.dp)
            }
        }
        Facts(place, day)
        for (measure in measures(day.hours, weather::airAt)) {
            val unit = measure.unit(show)
            Card(joined(stringResource(measure.title), unit)) { HourChart(day.hours, weather::airAt, measure, now, Modifier.padding(top = 8.dp, bottom = 16.dp), scroll) }
        }
    }
}

/** The day in numbers. */
@Composable
private fun Facts(place: Place, day: Day) {
    val show = LocalShow.current
    val sun = remember(place, day.date) { Astro.sun(place.lat, place.lon, day.date, place.clock) }
    val moon = remember(place, day.date) { Astro.moon(place.lat, place.lon, day.date, place.clock) }
    val phase = remember(place, day.date) { Astro.phase(day.date.atTime(12, 0).atZone(place.clock).toEpochSecond()) }
    val facts = buildList {
        val rain = joined(day.chance?.let(show::percent), day.rain?.let(show::fall))
        if (rain.isNotEmpty()) add(Triple(R.drawable.sym_rainy, stringResource(R.string.rain), rain))
        day.snow?.takeIf { it >= 0.1 }?.let { add(Triple(R.drawable.sym_rainy, stringResource(R.string.snow), stringResource(R.string.centimetres, show.plain(maxOf(1.0, it))))) }
        day.wind?.let { wind -> add(Triple(R.drawable.sym_air, stringResource(R.string.wind), joined(stringResource(R.string.up_to, show.speed(wind)), day.from?.let { stringResource(R.string.wind_from, show.direction(it)) }, day.gust?.takeIf { it > wind }?.let { stringResource(R.string.gusts_of, show.speed(it)) }))) }
        day.uv?.let { add(Triple(R.drawable.sym_light_mode, stringResource(R.string.uv), "${stringResource(R.string.up_to, show.plain(it))}, ${stringArrayResource(R.array.uv_levels)[uvLevel(it)].lowercase()}")) }
        day.sun?.let { add(Triple(R.drawable.sym_light_mode, stringResource(R.string.sunshine), show.lasting(it.toLong()))) }
        add(Triple(R.drawable.sym_light_mode, stringResource(R.string.sun), if (sun.rise == null && sun.set == null) stringResource(if (sun.up) R.string.sun_stays_up else R.string.sun_stays_down) else rising(sun, show)))
        add(Triple(R.drawable.sym_dark_mode, stringResource(R.string.moon), joined(stringArrayResource(R.array.moon_phases)[phase.part], rising(moon, show))))
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        facts.forEachIndexed { i, (icon, title, text) -> androidx.compose.material3.Surface(Modifier.fillMaxWidth(), groupShape(i, facts.size), MaterialTheme.colorScheme.surfaceBright) { Line(title, text, icon) } }
    }
}

@Composable
private fun rising(arc: Astro.Arc, show: Show) = joined(arc.rise?.let { "${stringResource(R.string.rises)} ${show.time(it)}" }, arc.set?.let { "${stringResource(R.string.sets)} ${show.time(it)}" })

/** An official warning in full, in the words of who gave it. */
@Composable
fun WarningScreen(state: State, id: String, alert: String) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val place = state.places.firstOrNull { it.id == id }
    val warning = place?.let(state::weather)?.alerts?.alerts?.firstOrNull { it.id == alert } ?: return LaunchedEffect(Unit) { nav.back() }
    val show = rememberShow(state.units, place.clock)
    Page(stringResource(R.string.warning)) {
        Column(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(12.dp)) {
            Card {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Sym(R.drawable.sym_warning, null, Modifier.size(32.dp), dangerColor(when (warning.severity) { local.weather.core.Severity.Extreme -> 4; local.weather.core.Severity.Severe -> 3; local.weather.core.Severity.Moderate -> 2; else -> 1 }))
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(warning.title, style = MaterialTheme.typography.titleLarge)
                        Text(joined(stringResource(warning.severity.text), show.period(warning.start, warning.end)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            for ((title, text) in listOf(R.string.what_comes to warning.text, R.string.what_to_do to warning.advice)) if (text.isNotBlank()) Card(stringResource(title)) {
                SelectionContainer { Text(text, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), style = MaterialTheme.typography.bodyLarge) }
            }
            if (warning.sender.isNotEmpty()) Text(stringResource(R.string.told_by, warning.sender), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (warning.link.isNotEmpty()) Act(stringResource(R.string.open_page), R.drawable.sym_open_in_new, Modifier.fillMaxWidth()) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(warning.link))) } }
        }
    }
}
