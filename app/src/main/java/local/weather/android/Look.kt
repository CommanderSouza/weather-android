package local.weather.android

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun Sym(@DrawableRes id: Int, description: String? = null, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(id), description, modifier.size(24.dp), tint)

@Composable
fun SymButton(@DrawableRes id: Int, description: String, enabled: Boolean = true, onClick: () -> Unit) = IconButton(onClick, enabled = enabled) { Sym(id, description) }

/** Escale's screens: surfaceContainer, with a top bar of the same colour that darkens when scrolled. */
val ScreenColor: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun barColors() = TopAppBarDefaults.topAppBarColors(containerColor = ScreenColor, scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, actions: @Composable () -> Unit = {}, onBack: (() -> Unit)? = LocalNav.current::back, content: @Composable ColumnScope.() -> Unit) {
    val nav = LocalNav.current
    Scaffold(
        containerColor = ScreenColor,
        topBar = { TopAppBar({ Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, colors = barColors(), navigationIcon = { if (onBack != null) SymButton(R.drawable.sym_arrow_back, stringResource(R.string.back), onClick = onBack) }, actions = { actions() }) },
        snackbarHost = { SnackbarHost(nav.snack) },
    ) { padding -> Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), content = content) }
}

/** The shape of row [index] of [count] in a list drawn as one Escale group. */
@Composable
fun groupShape(index: Int, count: Int): Shape {
    val outer = MaterialTheme.shapes.medium
    val inner = MaterialTheme.shapes.extraSmall
    return RoundedCornerShape(
        topStart = if (index == 0) outer.topStart else inner.topStart, topEnd = if (index == 0) outer.topEnd else inner.topEnd,
        bottomStart = if (index == count - 1) outer.bottomStart else inner.bottomStart, bottomEnd = if (index == count - 1) outer.bottomEnd else inner.bottomEnd,
    )
}

/** Collects the rows of a [Section], so that each knows its corners. */
class Rows {
    internal val all = mutableListOf<@Composable () -> Unit>()
    fun row(content: @Composable () -> Unit) {
        all += content
    }
}

/** Escale's preference group: a secondary title, and rows on surfaceBright, 2 dp apart. */
@Composable
fun Section(title: String? = null, rows: Rows.() -> Unit) = Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    val all = Rows().apply(rows).all
    if (all.isEmpty()) return@Column
    if (title != null) Text(title, Modifier.padding(start = 16.dp, top = 8.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
    all.forEachIndexed { i, row -> Surface(Modifier.fillMaxWidth(), shape = groupShape(i, all.size), color = MaterialTheme.colorScheme.surfaceBright) { row() } }
}

/** A row: an icon, a title with a detail under it, and controls at the end. */
@Composable
fun Line(
    title: String, detail: String? = null, @DrawableRes icon: Int? = null, enabled: Boolean = true, wrong: Boolean = false, start: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null, end: @Composable RowScope.() -> Unit = {},
) = Row(
    // Without an action it must not take touches either, or a row around it never gets them
    Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(enabled) { onClick() } else Modifier).heightIn(min = 56.dp).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (icon != null) Sym(icon, tint = MaterialTheme.colorScheme.primary)
    start?.invoke()
    Column(Modifier.weight(1f).padding(start = if (icon != null || start != null) 16.dp else 4.dp, end = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (!detail.isNullOrEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    }
    end()
}

@Composable
fun SwitchLine(title: String, detail: String?, on: Boolean, @DrawableRes icon: Int? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    Line(title, detail, icon, enabled, onClick = { onChange(!on) }) { Switch(on, onChange, enabled = enabled) }

/** Escale's connected button group: `large` outer corners and `small` inner ones, so it follows the roundness. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Choices(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val outer: CornerBasedShape = MaterialTheme.shapes.large
    val inner: CornerBasedShape = MaterialTheme.shapes.small
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        labels.forEachIndexed { i, label ->
            val start = if (i == 0) outer else inner
            val end = if (i == labels.lastIndex) outer else inner
            val shape = RoundedCornerShape(start.topStart, end.topEnd, end.bottomEnd, start.bottomStart)
            ToggleButton(
                i == selected, { onSelect(i) }, Modifier.weight(1f).height(40.dp), shapes = ToggleButtonShapes(shape, shape, shape), contentPadding = PaddingValues(horizontal = 8.dp),
                colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceBright),
            ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** A button of a screen, with Escale's corners. */
@Composable
fun Act(text: String, @DrawableRes icon: Int?, modifier: Modifier = Modifier, main: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val size = modifier.defaultMinSize(minHeight = 48.dp)
    val shape = MaterialTheme.shapes.medium
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Sym(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (main) Button(onClick, size, enabled, shape, content = content) else FilledTonalButton(onClick, size, enabled, shape, content = content)
}

/** An empty screen, as Escale's: an icon, a line, and a button for the next step. */
@Composable
fun Empty(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) =
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Sym(icon, null, Modifier.padding(bottom = 24.dp).size(64.dp), color)
        Text(text, Modifier.padding(bottom = 24.dp), style = MaterialTheme.typography.bodyMedium, color = color, textAlign = TextAlign.Center)
        action()
    }

/** Something the user should know, in one line, with what to do about it behind a tap. */
@Composable
fun Banner(text: String, @DrawableRes icon: Int, modifier: Modifier = Modifier, bad: Boolean = false, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.medium, if (bad) colors.errorContainer else colors.secondaryContainer) {
        Row(Modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Sym(icon)
            Text(text, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** A row whose menu holds [options]; it shows the one that is chosen. */
@Composable
fun <T> ChoiceLine(title: String, options: List<T>, chosen: T, name: @Composable (T) -> String, @DrawableRes icon: Int? = null, detail: String? = null, onChoose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Line(title, detail ?: name(chosen), icon, onClick = { open = true })
        DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
            for (option in options) DropdownMenuItem({ Text(name(option)) }, { open = false; onChoose(option) }, trailingIcon = if (option == chosen) ({ Sym(R.drawable.sym_check) }) else null)
        }
    }
}

/** What stands behind a danger from 0, harmless, to 5: green, yellow, orange, red, purple and brown, for both lights. */
@Composable
fun dangerColor(level: Int): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return Color((if (dark) DARK else LIGHT)[level.coerceIn(0, 5)])
}

private val LIGHT = longArrayOf(0xFF3F8F4F, 0xFFC29A00, 0xFFD9772B, 0xFFC8372D, 0xFF8A45A8, 0xFF6F3B2C)
private val DARK = longArrayOf(0xFF82C98C, 0xFFE3C64C, 0xFFF3A35C, 0xFFF08579, 0xFFCF9CE6, 0xFFC99684)

/** What there is of [parts], in one line. */
fun joined(vararg parts: String?): String = parts.filterNot { it.isNullOrEmpty() }.joinToString(" · ")
