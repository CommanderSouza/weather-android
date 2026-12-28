package local.weather.android

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import local.weather.core.Sky

/**
 * The same pictures as in Escale's weather widget: how they are put together is taken from its WeatherIcon.kt, which has them from
 * Kvaesitso (GPL-3.0). Drawn on a field of 24 dp that is stretched to [size].
 */
@Composable
fun SkyIcon(sky: Sky?, day: Boolean, size: Dp, modifier: Modifier = Modifier) = Box(modifier.size(size), Alignment.Center) {
    if (sky == null) return@Box
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density * (size / 24.dp), density.fontScale)) {
        Box(Modifier.size(24.dp), Alignment.Center) { Picture(sky, day) }
    }
}

private class Paint(surface: Color, content: Color) {
    val dark = surface.luminance() < 0.5f

    /** From the darkest cloud, 1, to the lightest, 5; a dark screen needs them turned round. */
    private val clouds = (if (dark) listOf(0.38f, 0.46f, 0.56f, 0.68f, 0.84f) else listOf(0.66f, 0.55f, 0.45f, 0.34f, 0.22f)).map { lerp(surface, content, it) }
    fun cloud(tone: Int) = clouds[tone - 1]
    val sun = if (dark) Color(0xFFF2BD4B) else Color(0xFFE6A100)
    val moon = lerp(surface, content, if (dark) 0.75f else 0.5f)
    val rain = if (dark) Color(0xFF7FB2F0) else Color(0xFF2B6FC0)
    val snow = if (dark) Color(0xFFE6EEF7) else Color(0xFF7F9DBB)
    val fog = lerp(surface, content, 0.6f)
}

@Composable
private fun Picture(sky: Sky, day: Boolean) {
    val paint = Paint(MaterialTheme.colorScheme.surfaceBright, MaterialTheme.colorScheme.onSurface)
    val wet = sky.wet
    val storm = sky.kind == Sky.Kind.Thunder
    val foggy = sky.kind == Sky.Kind.Fog
    val haze = sky == Sky.Haze
    if (sky == Sky.Squalls) return Part(painterResource(R.drawable.sym_air), paint.cloud(2), 24)
    if (sky == Sky.Clear || sky == Sky.MostlyClear || sky == Sky.PartlyCloudy || haze) {
        val part = sky == Sky.PartlyCloudy
        Part(painterResource(if (day) R.drawable.sym_light_mode_fill1 else R.drawable.sym_dark_mode_fill1), if (day) paint.sun else paint.moon, 24, if (part) 2f else 0f, if (part) -2f else 0f, if (part) 0.9f else 1f)
        if (part) Part(WeatherCloud, paint.cloud(5), 20, -1.5f, 2f)
        if (haze) Part(WeatherFog, paint.fog, 24, 3f, 4f)
        return
    }
    when (sky.kind) {
        Sky.Kind.Sleet -> if (sky == Sky.Hail) Part(WeatherHail, paint.snow, 32, 0f, 2f) else {
            Part(WeatherSleetSnow, paint.snow, 32, 0f, 2f)
            Part(WeatherSleetRain, paint.rain, 32, 0f, 2f)
        }
        Sky.Kind.Snow -> Part(WeatherHail, paint.snow, 32, 0f, 2f)
        Sky.Kind.Rain -> Part(if (sky.grade >= 3) WeatherRain else WeatherLightRain, paint.rain, 32, 0f, 2f)
        Sky.Kind.Thunder -> Part(WeatherRain, paint.rain, 32, 0f, 2f)
        else -> {}
    }
    if (storm) Part(painterResource(R.drawable.sym_bolt_fill1), paint.sun, 12, 1f, 6f)
    // The heavier the weather, the darker its three clouds
    val dark = if (storm || sky.kind == Sky.Kind.Rain && sky.grade >= 3) 1 else if (sky.kind == Sky.Kind.Snow || sky.kind == Sky.Kind.Rain && sky.grade < 2) 3 else 2
    Part(WeatherCloud, paint.cloud(dark), 20, 0f, if (wet) -7f else -2.5f, 1.4f)
    Part(WeatherCloud, paint.cloud(dark + 1), 20, -3f, if (wet) -3f else 1.5f, 1.1f)
    if (foggy) Part(WeatherFog, paint.fog, 24, 3f, 4f) else Part(WeatherCloud, paint.cloud(dark + 2), 32, 3f, if (wet) -2f else 2.5f)
}

@Composable
private fun Part(shape: ImageVector, color: Color, size: Int, x: Float = 0f, y: Float = 0f, scale: Float = 1f) = Part(rememberVectorPainter(shape), color, size, x, y, scale)

@Composable
private fun Part(shape: Painter, color: Color, size: Int, x: Float = 0f, y: Float = 0f, scale: Float = 1f) =
    Icon(shape, null, Modifier.size(size.dp).offset(x.dp, y.dp).scale(scale), color)
