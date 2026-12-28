package local.weather.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import local.escale.theme.EscaleTheme
import local.weather.core.Air
import local.weather.core.Hour
import local.weather.core.Rain
import local.weather.core.Sky
import local.weather.core.Slot

/** What the measures of [hours] have to show: those for which the source has at least two numbers. */
fun measures(hours: List<Hour>, air: (Long) -> Air?): List<Measure> = Measure.entries.filter { measure -> hours.count { measure.value(it, air(it.time)) != null } > 1 }

/** Numbers grow with the user's font, so the columns have to as well. */
@Composable
fun hourWidth() = 52.dp * LocalConfiguration.current.fontScale.coerceIn(1f, 1.6f)

/**
 * The hours side by side, with a [measure] of each as a curve or as bars. A screen reader hears one sentence for each hour. [now] marks
 * the running hour.
 */
@Composable
fun HourChart(hours: List<Hour>, air: (Long) -> Air?, measure: Measure, now: Long, modifier: Modifier = Modifier, scroll: ScrollState = rememberScrollState()) {
    val show = LocalShow.current
    val column = hourWidth()
    val values = hours.map { measure.value(it, air(it.time)) }
    val words = values.map { it?.let { value -> measure.write(show, value) }.orEmpty() }
    val pictures = measure in listOf(Measure.Temperature, Measure.Feels, Measure.Fall, Measure.Chance)
    Column(modifier.horizontalScroll(scroll).padding(horizontal = 8.dp)) {
        Row {
            hours.forEachIndexed { i, hour ->
                val running = now in hour.time until hour.end
                val time = if (running) stringResource(R.string.now) else show.hour(hour.time)
                val sky = Sky.of(hour.code)
                val chance = hour.chance?.takeIf { measure == Measure.Temperature && it >= 10 }?.let(show::percent)
                val sentence = listOfNotNull(show.time(hour.time), sky?.let { stringResource(it.text) }, "${words[i]} ${measure.unit(show)}".trim().ifEmpty { null }, chance).joinToString(", ")
                Column(Modifier.width(column).clearAndSetSemantics { contentDescription = sentence }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(time, style = MaterialTheme.typography.labelMedium, color = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    if (pictures) SkyIcon(sky, hour.day, 28.dp, Modifier.padding(top = 8.dp))
                }
            }
        }
        val curve = MaterialTheme.colorScheme.primary
        val bar = MaterialTheme.colorScheme.primary
        val dangers = List(6) { dangerColor(it) }
        val label = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurface)
        val measurer = rememberTextMeasurer(cacheSize = 32)
        val corner = EscaleTheme.scaled(6.dp)
        Canvas(Modifier.width(column * hours.size).height(if (measure.kind == Kind.Curve) 84.dp else 96.dp).padding(top = 8.dp)) {
            val step = column.toPx()
            val known = values.filterNotNull()
            if (known.isEmpty()) return@Canvas
            val texts = words.map { measurer.measure(it, label) }
            val head = texts.maxOf { it.size.height } + 4.dp.toPx()
            fun middle(i: Int) = i * step + step / 2
            val tops = if (measure.kind == Kind.Curve) {
                val low = known.min()
                val range = (known.max() - low).coerceAtLeast(4.0) // a flat day looks flat
                val space = size.height - head - 10.dp.toPx()
                values.map { it?.let { value -> head + 4.dp.toPx() + (space * (1 - (value - low) / range)).toFloat() } }
            } else {
                val range = maxOf(known.max(), measure.least)
                values.map { it?.let { value -> size.height - ((size.height - head) * (value / range)).toFloat().coerceAtLeast(if (value > 0) 3.dp.toPx() else 1.dp.toPx()) } }
            }
            if (measure.kind == Kind.Curve) {
                val path = Path()
                var last: Offset? = null
                tops.forEachIndexed { i, top ->
                    val point = top?.let { Offset(middle(i), it) }
                    val from = last
                    if (point != null) if (from == null) path.moveTo(point.x, point.y) else path.cubicTo((from.x + point.x) / 2, from.y, (from.x + point.x) / 2, point.y, point.x, point.y)
                    last = point
                }
                drawPath(path, curve, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            } else {
                val width = minOf(28.dp.toPx(), step * 0.6f)
                tops.forEachIndexed { i, top ->
                    if (top == null) return@forEachIndexed
                    val round = CornerRadius(minOf(corner.toPx(), size.height - top))
                    val shape = RoundRect(middle(i) - width / 2, top, middle(i) + width / 2, size.height, topLeftCornerRadius = round, topRightCornerRadius = round)
                    drawPath(Path().apply { addRoundRect(shape) }, measure.danger(values[i]!!)?.let(dangers::get) ?: bar)
                }
            }
            texts.forEachIndexed { i, text -> tops[i]?.let { top -> drawText(text, topLeft = Offset(middle(i) - text.size.width / 2f, top - text.size.height - 4.dp.toPx())) } }
        }
        if (measure == Measure.Temperature && hours.any { (it.chance ?: 0) >= 10 }) Row(Modifier.padding(top = 4.dp).clearAndSetSemantics {}) {
            for (hour in hours) Text(
                hour.chance?.takeIf { it >= 10 }?.let(show::percent).orEmpty(), Modifier.width(column),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary, textAlign = TextAlign.Center, maxLines = 1,
            )
        }
    }
}

/** The rain of the next two hours by the quarter. */
@Composable
fun RainChart(slots: List<Slot>, now: Long, modifier: Modifier = Modifier) {
    val show = LocalShow.current
    val near = Rain.near(slots, now)
    val color = MaterialTheme.colorScheme.primary
    val ground = MaterialTheme.colorScheme.outlineVariant
    val corner = EscaleTheme.scaled(6.dp)
    Column(modifier.fillMaxWidth().clearAndSetSemantics {}) {
        Canvas(Modifier.fillMaxWidth().height(48.dp)) {
            if (near.isEmpty()) return@Canvas
            val step = size.width / near.size
            val gap = 4.dp.toPx()
            // Moderate rain, 4 mm in an hour, fills the height; more grows with it
            val most = maxOf(4.0, near.maxOf { it.rate })
            near.forEachIndexed { i, slot ->
                val height = (size.height * (slot.rate / most)).toFloat()
                val wet = slot.rate >= Rain.WET
                val top = size.height - height.coerceAtLeast(if (wet) 5.dp.toPx() else 2.dp.toPx())
                val round = if (wet) CornerRadius(minOf(corner.toPx(), size.height - top)) else CornerRadius.Zero
                drawPath(Path().apply { addRoundRect(RoundRect(i * step + gap / 2, top, (i + 1) * step - gap / 2, size.height, topLeftCornerRadius = round, topRightCornerRadius = round)) }, if (wet) color else ground)
            }
        }
        if (near.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
            for (at in listOf(near.first().time, near[near.size / 2].time, near.last().let { it.time + it.minutes * 60 })) Text(show.time(at), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Where a day's warmth lies between the coldest and the warmest of all days. */
@Composable
fun RangeBar(low: Double, high: Double, lowest: Double, highest: Double, modifier: Modifier = Modifier) {
    val ground = MaterialTheme.colorScheme.outlineVariant
    val color = MaterialTheme.colorScheme.primary
    val corner = EscaleTheme.scaled(4.dp)
    Canvas(modifier.height(6.dp)) {
        val range = (highest - lowest).coerceAtLeast(1.0)
        val round = CornerRadius(minOf(corner.toPx(), size.height / 2))
        drawRoundRect(ground, cornerRadius = round)
        val start = ((low - lowest) / range * size.width).toFloat()
        val width = ((high - low) / range * size.width).toFloat().coerceAtLeast(size.height)
        drawRoundRect(color, Offset(start.coerceAtMost(size.width - width), 0f), Size(width, size.height), round)
    }
}
