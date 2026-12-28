package local.weather.android

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import local.weather.core.Astro
import local.weather.core.Block
import local.weather.core.Day
import local.weather.core.HOUR
import local.weather.core.Hour
import local.weather.core.Place
import local.weather.core.Pollutant
import local.weather.core.Weather
import local.weather.core.index
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.roundToInt

/** Whether the sources told what a small card shows; the sun and the moon need none. */
fun hasSmall(block: Block, weather: Weather, hour: Hour, now: Long): Boolean = when (block) {
    Block.Wind -> hour.wind != null
    Block.Air -> weather.airAt(now)?.index != null
    Block.Uv -> hour.uv != null
    Block.Humidity -> hour.humidity != null
    Block.Pressure -> hour.pressure != null
    Block.Visibility -> hour.visibility != null
    Block.Sun, Block.Moon -> true
    else -> false
}

@Composable
fun SmallRow(blocks: List<Block>, weather: Weather, place: Place, days: List<Day>, hour: Hour, today: LocalDate, now: Long) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
        for (block in blocks) Box(Modifier.weight(1f).fillMaxHeight()) { Small(block, weather, place, days, hour, today, now) }
    }

@Composable
private fun Small(block: Block, weather: Weather, place: Place, days: List<Day>, hour: Hour, today: LocalDate, now: Long) {
    val show = LocalShow.current
    val title = stringResource(block.title)
    when (block) {
        Block.Wind -> Fact(title, R.drawable.sym_air, show.speed(hour.wind!!), listOfNotNull(hour.from?.let { stringResource(R.string.wind_from, show.direction(it)) }, hour.gust?.takeIf { it > hour.wind }?.let { stringResource(R.string.gusts_of, show.speed(it)) })) {
            // The arrow flies with the wind; the symbol points up
            hour.from?.let { Sym(R.drawable.sym_navigation, null, Modifier.size(32.dp).rotate((it + 180).toFloat()), MaterialTheme.colorScheme.primary) }
        }
        Block.Air -> {
            val air = weather.airAt(now)!!
            val index = air.index!!
            val worst = Pollutant.entries.take(4).maxBy { it.index(air) ?: -1 }
            Fact(title, R.drawable.sym_forest, "$index", listOf(stringArrayResource(R.array.air_levels)[Pollutant.level(index)], stringResource(R.string.mostly, worst.title))) { Dot(Pollutant.level(index)) }
        }
        Block.Uv -> {
            val most = days.firstOrNull { it.date == today }?.hours?.filter { it.end > now }?.mapNotNull { it.uv }?.maxOrNull()
            Fact(title, R.drawable.sym_light_mode, show.plain(hour.uv!!), listOfNotNull(stringArrayResource(R.array.uv_levels)[uvLevel(hour.uv)], most?.takeIf { it.roundToInt() > hour.uv.roundToInt() }?.let { stringResource(R.string.up_to_today, show.plain(it)) })) { Dot(uvLevel(hour.uv)) }
        }
        Block.Humidity -> Fact(title, R.drawable.sym_humidity_mid, show.percent(hour.humidity!!), listOfNotNull(hour.dew?.let { "${stringResource(R.string.dew_point)} ${show.degrees(it)}" }))
        Block.Pressure -> {
            val later = weather.forecast?.hours?.firstOrNull { it.time >= now + 3 * HOUR }?.pressure
            val change = later?.minus(hour.pressure!!)
            Fact(title, R.drawable.sym_speed, show.pressure(hour.pressure!!), listOfNotNull(change?.let { stringResource(if (it > 1) R.string.rising else if (it < -1) R.string.falling else R.string.steady) }))
        }
        Block.Visibility -> Fact(title, R.drawable.sym_visibility, show.length(hour.visibility!!), listOf(stringResource(if (hour.visibility < 1000) R.string.sees_fog else if (hour.visibility < 4000) R.string.sees_poor else if (hour.visibility < 10_000) R.string.sees_fair else R.string.sees_good)))
        Block.Sun -> {
            val sun = remember(place, today) { Astro.sun(place.lat, place.lon, today, place.clock) }
            val light = if (sun.rise != null && sun.set != null && sun.set > sun.rise) stringResource(R.string.daylight, show.lasting(sun.set - sun.rise)) else null
            Rises(title, R.drawable.sym_light_mode, sun, light, if (sun.up) R.string.sun_stays_up else R.string.sun_stays_down)
        }
        Block.Moon -> {
            val moon = remember(place, today) { Astro.moon(place.lat, place.lon, today, place.clock) }
            val phase = remember(now / HOUR) { Astro.phase(now) }
            Rises(title, R.drawable.sym_dark_mode, moon, "${stringArrayResource(R.array.moon_phases)[phase.part]}, ${show.percent(phase.lit)}", if (moon.up) R.string.moon_stays_up else R.string.moon_stays_down) {
                Moon(phase, south = place.lat < 0, 32.dp)
            }
        }
        else -> {}
    }
}

@Composable
private fun Frame(title: String, @DrawableRes icon: Int, content: @Composable () -> Unit) = Surface(Modifier.fillMaxWidth().fillMaxHeight(), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceBright) {
    Column(Modifier.heightIn(min = 120.dp).padding(16.dp)) {
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Sym(icon, null, Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
            Text(title, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary, maxLines = 1)
        }
        content()
    }
}

@Composable
private fun Fact(title: String, @DrawableRes icon: Int, value: String, details: List<String>, end: @Composable () -> Unit = {}) = Frame(title, icon) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        end()
    }
    Spacer(Modifier.height(4.dp))
    for (detail in details) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Rises(title: String, @DrawableRes icon: Int, arc: Astro.Arc, detail: String?, stays: Int, end: @Composable () -> Unit = {}) = Frame(title, icon) {
    val show = LocalShow.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (arc.rise == null && arc.set == null) Text(stringResource(stays), style = MaterialTheme.typography.bodyLarge)
            // In the order in which they come
            for ((at, rises) in listOfNotNull(arc.rise?.let { it to true }, arc.set?.let { it to false }).sortedBy { it.first }) Row(verticalAlignment = Alignment.CenterVertically) {
                Sym(if (rises) R.drawable.sym_arrow_upward else R.drawable.sym_arrow_downward, stringResource(if (rises) R.string.rises else R.string.sets), Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                Text(show.time(at), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
        end()
    }
    if (detail != null) Text(detail, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Dot(level: Int) {
    val color = dangerColor(level)
    Canvas(Modifier.size(16.dp)) { drawCircle(color) }
}

/** The moon as it stands in the sky; seen from the [south], its light grows from the left. */
@Composable
fun Moon(phase: Astro.Phase, south: Boolean, size: Dp) {
    val dark = MaterialTheme.colorScheme.outlineVariant
    val lit = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(size)) {
        val waning = phase.part > 4
        val r = this.size.width / 2
        drawCircle(dark)
        // Half the disc, and the edge of the light, which is an ellipse
        val half = Path().apply { addArc(Rect(Offset.Zero, this@Canvas.size), -90f, 180f) }
        val bulge = abs(cos(phase.part * PI / 4)).toFloat()
        val edge = Path().apply { addOval(Rect(Offset(r - r * bulge, 0f), Size(2 * r * bulge, 2 * r))) }
        val light = when (phase.part) {
            0 -> return@Canvas
            4 -> return@Canvas drawCircle(lit)
            1, 7 -> Path.combine(PathOperation.Difference, half, edge)
            3, 5 -> Path.combine(PathOperation.Union, half, edge)
            else -> half
        }
        scale(if (waning != south) -1f else 1f, 1f) { drawPath(light, lit) }
    }
}
