package local.weather.android

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import local.escale.theme.EscaleTheme
import local.weather.core.Asked
import local.weather.core.Place
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    /** What other apps asked for, until the app has dealt with it. */
    private val asked = mutableStateListOf<Intent>()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Station.init(this)
        if (savedInstanceState == null) asked += intent
        setContent { EscaleTheme { Root(asked) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        asked += intent
    }

    override fun onStart() {
        super.onStart()
        Station.open = true
        if (Station.state.value.loaded) Station.lookAll() else asked += Intent(ACTION_LOOK)
    }

    override fun onStop() {
        super.onStop()
        Station.open = false
    }

    companion object {
        /** Opens the warning whose `id` is given. */
        const val ACTION_WARNING = "local.weather.action.WARNING"
        internal const val ACTION_LOOK = "local.weather.action.LOOK"
    }
}

sealed interface Screen {
    data class OneDay(val place: String, val date: LocalDate) : Screen
    data class Warning(val place: String, val id: String) : Screen
    data object Places : Screen
    data object Settings : Screen
    data object Blocks : Screen
    data object Sites : Screen
}

/** Where the screens go. */
class Nav(private val scope: CoroutineScope, val snack: SnackbarHostState) {
    val stack: SnapshotStateList<Screen> = mutableStateListOf()

    /** The place that the main screen shows, by its id. */
    var place by mutableStateOf<String?>(null)

    /** What is looked for on the screen of the places. */
    var query by mutableStateOf("")

    fun go(screen: Screen) {
        if (stack.lastOrNull() != screen) stack += screen
    }

    fun back() {
        if (stack.removeLastOrNull() == Screen.Places) query = ""
    }

    /** Shows a place on the main screen. */
    fun show(id: String) {
        place = id
        query = ""
        stack.clear()
    }

    fun say(text: String) {
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            snack.showSnackbar(text)
        }
    }

    fun open(intent: Intent, places: List<Place>) {
        when (intent.action) {
            MainActivity.ACTION_LOOK -> Station.lookAll()
            MainActivity.ACTION_WARNING -> places.firstOrNull()?.let { first ->
                show(first.id)
                go(Screen.Warning(first.id, intent.getStringExtra("id") ?: return))
            }
            Intent.ACTION_SEARCH -> search(intent.getStringExtra(SearchManager.QUERY).orEmpty())
            Intent.ACTION_VIEW -> {
                val (place, words) = Asked.link(Uri.decode(intent.dataString ?: return).replace('+', ' '))
                if (place != null) search("${place.lat}, ${place.lon} ${place.name.takeIf { it.any(Char::isLetter) }.orEmpty()}".trim()) else if (words != null) search(words)
            }
        }
    }

    private fun search(words: String) {
        stack.clear()
        query = words.trim()
        go(Screen.Places)
    }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("No navigation") }

/** The time, which goes on while the app is open. */
@Composable
fun rememberNow(): Long = produceState(now()) {
    while (true) {
        delay(60_000 - System.currentTimeMillis() % 60_000)
        value = now()
    }
}.value

@Composable
private fun Root(asked: SnapshotStateList<Intent>) {
    val state by Station.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val nav = remember { Nav(scope, SnackbarHostState()) }
    LaunchedEffect(asked.size, state.loaded) { if (state.loaded) while (asked.isNotEmpty()) nav.open(asked.removeAt(0), state.places) }
    if (state.places.isNotEmpty() && state.settings.tellWarnings) AskOnce()

    Surface(Modifier.fillMaxSize(), color = ScreenColor) {
        CompositionLocalProvider(LocalNav provides nav) {
            if (!state.loaded) return@CompositionLocalProvider
            val now = rememberNow()
            // Left open, the app goes on looking
            LaunchedEffect(now / (20 * 60)) { Station.lookAll() }
            // The main screen stays underneath, where it was scrolled to
            if (state.places.isNotEmpty()) MainScreen(state, now) else Welcome()
            val top = nav.stack.lastOrNull()
            if (top != null) Box(Modifier.fillMaxSize()) {
                BackHandler { nav.back() }
                when (top) {
                    is Screen.OneDay -> DayScreen(state, top.place, top.date, now)
                    is Screen.Warning -> WarningScreen(state, top.place, top.id)
                    Screen.Places -> PlacesScreen(state, now)
                    Screen.Settings -> SettingsScreen(state)
                    Screen.Blocks -> BlocksScreen(state)
                    Screen.Sites -> SitesScreen(state)
                }
            }
        }
    }
}

/** Official warnings are on from the start, so Android's permission to tell them is asked for once, when there is a place. */
@Composable
private fun AskOnce() {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val told = context.getSharedPreferences("told", Context.MODE_PRIVATE)
        if (News.allowed(context) || told.getBoolean("asked", false)) return@LaunchedEffect
        told.edit().putBoolean("asked", true).apply()
        ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
