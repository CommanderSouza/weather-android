package local.weather.android

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import local.escale.theme.EscaleTheme
import local.weather.core.Block
import local.weather.core.HOUR
import local.weather.core.days
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/**
 * The screens with made-up weather, drawn on the JVM in light and dark and with Escale's square and round corners.
 * `gradle :app:recordRoborazziDebug` redraws src/test/screenshots.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h800dp-xhdpi")
class ScreensTest(private val dark: Boolean, private val corner: Int) {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val name = (if (dark) "dark" else "light") + "_r$corner"
    private val state = Sample.state
    private val now = Sample.now

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(Sample.zone))
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        SampleTheme.use(context, corner)
        Station.init(context)
    }

    private fun shoot(file: String, prepare: Nav.() -> Unit = {}, content: @Composable () -> Unit) = captureRoboImage("src/test/screenshots/${file}_$name.png") {
        EscaleTheme {
            val scope = rememberCoroutineScope()
            val nav = remember { Nav(scope, SnackbarHostState()).apply(prepare) }
            CompositionLocalProvider(LocalNav provides nav) { content() }
        }
    }

    @Test fun main() = shoot("main") { MainScreen(state, now) }

    /** What lies further down on the main screen. */
    @Test @Config(qualifiers = "w400dp-h2300dp-xhdpi") fun whole() = shoot("main_whole") { MainScreen(state, now) }

    @Test @Config(qualifiers = "w400dp-h1300dp-xhdpi") fun clear() = shoot("main_far_north", { place = Sample.tromso.id }) {
        MainScreen(state.copy(troubles = mapOf(Sample.tromso.id to mapOf(Part.Forecast to Trouble.Offline))), now)
    }

    @Test fun lost() = shoot("main_lost") {
        MainScreen(state.copy(settings = state.settings.copy(places = listOf(local.weather.core.Place.Here)), weathers = emptyMap(), troubles = mapOf("here" to mapOf(Part.Position to Trouble.NoPermission))), now)
    }

    @Test @Config(qualifiers = "w400dp-h2300dp-xhdpi") fun day() = shoot("day") { DayScreen(state, "here", Sample.weather.forecast!!.days(Sample.zone)[2].date, now) }

    @Test fun warning() = shoot("warning") { WarningScreen(state, "here", "a") }

    @Test fun places() = shoot("places") { PlacesList(state, null, now) }

    @Test fun search() = shoot("search", { query = "Lisb" }) { PlacesList(state, Search.Found(listOf(Sample.lisbon, Sample.lisbon.copy(id = "x", name = "Lisbon", region = "Maine, United States"))), now) }

    @Test fun nothingFound() = shoot("search_none", { query = "Xyzzy" }) { PlacesList(state, Search.Found(emptyList()), now) }

    @Test fun welcome() = shoot("welcome") { Welcome() }

    @Test @Config(qualifiers = "w400dp-h1500dp-xhdpi") fun settings() = shoot("settings") { SettingsScreen(state) }

    @Test fun blocks() = shoot("cards") { BlocksScreen(state.copy(settings = state.settings.copy(hidden = setOf(Block.Moon)))) }

    @Test @Config(qualifiers = "w400dp-h900dp-xhdpi") fun sites() = shoot("sites") { SitesScreen(state) }

    @Test @Config(qualifiers = "pt-rBR-w400dp-h2300dp-xhdpi") fun portuguese() {
        if (!dark && corner == 24) shoot("main_whole_pt") { MainScreen(state, now + HOUR) }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark {0}, roundness {1}")
        fun looks() = listOf(arrayOf<Any>(false, 0), arrayOf<Any>(false, 24), arrayOf<Any>(true, 0), arrayOf<Any>(true, 24))
    }
}
