package local.weather.android

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import local.weather.core.Asked
import local.weather.core.Place
import local.weather.core.Sky
import local.weather.core.Source
import java.io.IOException

/** What a search has come to. */
sealed interface Search {
    data object Running : Search
    data class Found(val places: List<Place>) : Search
    data class Failed(val trouble: Trouble) : Search
}

/** Follows the phone, once Android's permission is there. */
@Composable
fun rememberFollow(): () -> Unit {
    val nav = LocalNav.current
    val refused = stringResource(R.string.trouble_permission)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { given ->
        if (given) {
            Station.add(Place.Here)
            nav.show(Place.Here.id)
        } else nav.say(refused)
    }
    return { ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
}

/** The first start: where to look, and who will hear of it. */
@Composable
fun Welcome() {
    val nav = LocalNav.current
    val follow = rememberFollow()
    Scaffold(containerColor = ScreenColor, snackbarHost = { SnackbarHost(nav.snack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            SkyIcon(Sky.PartlyCloudy, true, 112.dp)
            Text(stringResource(R.string.welcome), Modifier.padding(top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(stringResource(R.string.welcome_text), Modifier.padding(bottom = 24.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Act(stringResource(R.string.follow), R.drawable.sym_navigation, Modifier.fillMaxWidth(), main = true, onClick = follow)
            Act(stringResource(R.string.search_places), R.drawable.sym_search, Modifier.fillMaxWidth().padding(top = 8.dp)) { nav.go(Screen.Places) }
            Text(stringResource(R.string.welcome_privacy), Modifier.padding(top = 24.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun PlacesScreen(state: State, now: Long) {
    val nav = LocalNav.current
    var search by remember { mutableStateOf<Search?>(null) }
    LaunchedEffect(nav.query) {
        val words = nav.query.trim()
        search = null
        if (words.length < 2) return@LaunchedEffect
        // Coordinates need no site
        Asked.coordinates(words)?.let { return@LaunchedEffect Unit.also { _ -> search = Search.Found(listOf(it)) } }
        search = Search.Running
        delay(400) // while typing
        search = try {
            Search.Found(Station.search(words))
        } catch (e: IOException) {
            Search.Failed(Station.trouble(e))
        }
    }
    PlacesList(state, search, now)
}

/** The places, or what the search found. */
@Composable
fun PlacesList(state: State, search: Search?, now: Long) {
    val nav = LocalNav.current
    val follow = rememberFollow()
    Scaffold(
        containerColor = ScreenColor,
        topBar = {
            Row(Modifier.statusBarsPadding().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SymButton(R.drawable.sym_arrow_back, stringResource(R.string.back), onClick = nav::back)
                SearchBar(nav.query, Modifier.weight(1f)) { nav.query = it }
            }
        },
        snackbarHost = { SnackbarHost(nav.snack) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            when (search) {
                Search.Running -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                is Search.Failed -> item { Empty(R.drawable.sym_error, stringResource(search.trouble.text)) }
                is Search.Found -> {
                    if (search.places.isEmpty()) item { Empty(R.drawable.sym_search, stringResource(R.string.no_place)) }
                    itemsIndexed(search.places, key = { _, place -> place.id }) { i, place ->
                        Surface(Modifier.fillMaxWidth(), groupShape(i, search.places.size), MaterialTheme.colorScheme.surfaceBright) {
                            val there = state.places.any { it.id == place.id }
                            Line(place.name, place.region, R.drawable.sym_location_on, onClick = { Station.add(place); nav.show(place.id) }) { if (there) Sym(R.drawable.sym_check, stringResource(R.string.is_there), tint = MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
                null -> {
                    if (state.places.none { it.here }) item {
                        Surface(Modifier.fillMaxWidth().padding(bottom = 10.dp), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceBright) { Line(stringResource(R.string.follow), stringResource(R.string.follow_detail), R.drawable.sym_navigation, onClick = follow) }
                    }
                    itemsIndexed(state.places, key = { _, place -> place.id }) { i, place -> PlaceRow(state, place, i, now) }
                    if (state.places.isNotEmpty()) item { Text(stringResource(R.string.first_place), Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    else item { Empty(R.drawable.sym_search, stringResource(R.string.type_a_place)) }
                }
            }
        }
    }
}

@Composable
private fun PlaceRow(state: State, place: Place, i: Int, now: Long) = Surface(Modifier.fillMaxWidth(), groupShape(i, state.places.size), MaterialTheme.colorScheme.surfaceBright) {
    val nav = LocalNav.current
    val show = rememberShow(state.units, place.clock)
    val hour = state.weather(place)?.at(now)
    var open by remember { mutableStateOf(false) }
    val name = if (place.here) if (place.name.isEmpty()) stringResource(R.string.here) else "${place.name} · ${stringResource(R.string.here)}" else place.name
    Line(name, joined(place.region, place.source?.title), start = { SkyIcon(Sky.of(hour?.code), hour?.day != false, 32.dp) }, onClick = { nav.show(place.id) }) {
        Text(hour?.temp?.let(show::degrees).orEmpty(), style = MaterialTheme.typography.titleMedium)
        Box {
            SymButton(R.drawable.sym_more_vert, stringResource(R.string.more)) { open = true }
            DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
                if (i > 0) DropdownMenuItem({ Text(stringResource(R.string.move_up)) }, { open = false; Station.change { it.move(place, up = true) } }, leadingIcon = { Sym(R.drawable.sym_arrow_upward) })
                if (i < state.places.lastIndex) DropdownMenuItem({ Text(stringResource(R.string.move_down)) }, { open = false; Station.change { it.move(place, up = false) } }, leadingIcon = { Sym(R.drawable.sym_arrow_downward) })
                for (source in listOf(null) + Source.entries) DropdownMenuItem(
                    { Text(source?.title ?: stringResource(R.string.source_as_set, state.settings.source.title)) },
                    { open = false; Station.change { settings -> settings.copy(places = settings.places.map { if (it.id == place.id) it.copy(source = source) else it }) } },
                    leadingIcon = { if (place.source == source) Sym(R.drawable.sym_check) else Box(Modifier.size(24.dp)) },
                )
                DropdownMenuItem({ Text(stringResource(R.string.remove)) }, { open = false; Station.remove(place) }, leadingIcon = { Sym(R.drawable.sym_delete) })
            }
        }
    }
}

/** Escale's search field. */
@Composable
private fun SearchBar(query: String, modifier: Modifier = Modifier, onQuery: (String) -> Unit) {
    val focus = LocalFocusManager.current
    Surface(modifier.fillMaxWidth().height(48.dp), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Sym(R.drawable.sym_search, null, Modifier.padding(horizontal = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                val style = MaterialTheme.typography.bodyLarge
                if (query.isEmpty()) Text(stringResource(R.string.search_places), style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicTextField(
                    query, onQuery, Modifier.fillMaxWidth(), singleLine = true, textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                )
            }
            if (query.isNotEmpty()) SymButton(R.drawable.sym_close, stringResource(R.string.clear)) { onQuery("") }
        }
    }
}
