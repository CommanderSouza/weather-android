// From Escale, which has them from Kvaesitso (GPL-3.0): app/ui/.../component/weather/Graphics.kt.
package local.weather.android

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun weatherIcon(
    name: String,
    path: PathBuilder.() -> Unit,
): ImageVector {
    return ImageVector.Builder(
        name = name,
        defaultHeight = 24.dp,
        defaultWidth = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
            pathBuilder = path
        )
    }.build()
}

internal val WeatherCloud = weatherIcon("WeatherCloud") {
    moveTo(15.240234f, 6.953125f)
    arcTo(4.2818656f, 4.2818656f, 0f, false, false, 11.722656f, 8.7949219f)
    arcTo(3.8614116f, 3.8614116f, 0f, false, false, 9.2871094f, 7.9296875f)
    arcTo(3.8614116f, 3.8614116f, 0f, false, false, 5.4257812f, 11.791016f)
    arcTo(3.8614116f, 3.8614116f, 0f, false, false, 5.4335938f, 12.035156f)
    arcTo(3.0096498f, 3.0096498f, 0f, false, false, 4.8671875f, 11.980469f)
    arcTo(3.0096498f, 3.0096498f, 0f, false, false, 1.8574219f, 14.990234f)
    arcTo(3.0096498f, 3.0096498f, 0f, false, false, 4.8671875f, 18f)
    arcTo(3.0096498f, 3.0096498f, 0f, false, false, 4.9316406f, 18f)
    lineTo(19.220703f, 18f)
    lineTo(19.220703f, 17.998047f)
    arcTo(2.5873528f, 2.5873528f, 0f, false, false, 21.742188f, 15.412109f)
    arcTo(2.5873528f, 2.5873528f, 0f, false, false, 19.214844f, 12.826172f)
    arcTo(4.2818656f, 4.2818656f, 0f, false, false, 19.523438f, 11.234375f)
    arcTo(4.2818656f, 4.2818656f, 0f, false, false, 15.240234f, 6.953125f)
    close()
}

internal val WeatherLightRain = weatherIcon("WeatherLightRain") {
    moveTo(7.7747158f, 16.298471f)
    curveTo(7.7747158f, 16.298471f, 6.3149844f, 17.454229f, 6.1717047f, 18.266809f)
    arcTo(1.237673f, 1.237673f, 0f, false, false, 7.1769077f, 19.699334f)
    arcTo(1.237673f, 1.237673f, 0f, false, false, 8.6094328f, 18.696345f)
    curveTo(8.7527126f, 17.883765f, 7.7747158f, 16.298471f, 7.7747158f, 16.298471f)
    close()
    moveTo(12.3092f, 16.298471f)
    curveTo(12.3092f, 16.298471f, 10.849468f, 17.454229f, 10.706189f, 18.266809f)
    arcTo(1.237673f, 1.237673f, 0f, false, false, 11.711392f, 19.699334f)
    arcTo(1.237673f, 1.237673f, 0f, false, false, 13.143917f, 18.696345f)
    curveTo(13.287198f, 17.883765f, 12.3092f, 16.298471f, 12.3092f, 16.298471f)
    close()
    moveTo(16.843685f, 16.298471f)
    curveTo(16.843685f, 16.298471f, 15.383952f, 17.454229f, 15.240673f, 18.266809f)
    arcTo(1.237673f, 1.237673f, 0f, false, false, 16.245876f, 19.699334f)
    arcTo(1.237673f, 1.237673f, 0f, false, false, 17.678401f, 18.696345f)
    curveTo(17.821682f, 17.883765f, 16.843685f, 16.298471f, 16.843685f, 16.298471f)
    close()
}

internal val WeatherHail = weatherIcon("WeatherHail") {
    moveTo(7.4093667f, 16.258438f)
    curveTo(6.6975174f, 16.235656f, 6.09006f, 16.947847f, 6.2243877f, 17.647106f)
    curveTo(6.3138584f, 18.353739f, 7.1127111f, 18.841403f, 7.7821731f, 18.599057f)
    curveTo(8.4660776f, 18.399808f, 8.8227568f, 17.533933f, 8.4775745f, 16.910825f)
    curveTo(8.2792236f, 16.515419f, 7.8517895f, 16.254332f, 7.4093667f, 16.258438f)
    close()
    moveTo(11.935705f, 16.258438f)
    curveTo(11.223856f, 16.235656f, 10.616399f, 16.947847f, 10.750726f, 17.647106f)
    curveTo(10.840183f, 18.35367f, 11.639079f, 18.841563f, 12.308486f, 18.598897f)
    curveTo(12.992113f, 18.399396f, 13.348471f, 17.533766f, 13.003396f, 16.910825f)
    curveTo(12.805121f, 16.51558f, 12.377952f, 16.254528f, 11.935705f, 16.258438f)
    close()
    moveTo(16.462044f, 16.258438f)
    curveTo(15.750195f, 16.235656f, 15.142737f, 16.947847f, 15.277065f, 17.647106f)
    curveTo(15.366522f, 18.35367f, 16.165418f, 18.841563f, 16.834825f, 18.598897f)
    curveTo(17.518452f, 18.399396f, 17.87481f, 17.533766f, 17.529735f, 16.910825f)
    curveTo(17.331459f, 16.51558f, 16.904291f, 16.254528f, 16.462044f, 16.258438f)
    close()
}

internal val WeatherSleetSnow = weatherIcon("WeatherSleetSnow") {
    moveTo(11.935705f, 16.258438f)
    curveTo(11.223856f, 16.235656f, 10.616399f, 16.947847f, 10.750726f, 17.647106f)
    curveTo(10.840183f, 18.35367f, 11.639079f, 18.841563f, 12.308486f, 18.598897f)
    curveTo(12.992113f, 18.399396f, 13.348471f, 17.533766f, 13.003396f, 16.910825f)
    curveTo(12.805121f, 16.51558f, 12.377952f, 16.254528f, 11.935705f, 16.258438f)
    close()
}

internal val WeatherSleetRain = weatherIcon("WeatherSleetRain") {
    moveTo(6.347656f, 15.96875f)
    curveTo(5.938469f, 15.896599f, 5.550666f, 16.166984f, 5.478515f, 16.576172f)
    lineTo(5.044922f, 19.039062f)
    curveTo(4.972771f, 19.44825f, 5.243156f, 19.836052f, 5.652344f, 19.908203f)
    curveTo(6.061531f, 19.980354f, 6.449333f, 19.708016f, 6.521484f, 19.298828f)
    lineTo(6.955078f, 16.837891f)
    curveTo(7.0272288f, 16.428703f, 6.7568437f, 16.040901f, 6.347656f, 15.96875f)
    close()
    moveTo(18.347656f, 15.96875f)
    curveTo(17.938469f, 15.896599f, 17.550666f, 16.166984f, 17.478516f, 16.576172f)
    lineTo(17.044922f, 19.039062f)
    curveTo(16.972771f, 19.44825f, 17.243156f, 19.836052f, 17.652344f, 19.908203f)
    curveTo(18.061531f, 19.980354f, 18.449333f, 19.708016f, 18.521484f, 19.298828f)
    lineTo(18.955078f, 16.837891f)
    curveTo(19.027229f, 16.428703f, 18.756844f, 16.040901f, 18.347656f, 15.96875f)
    close()
}

internal val WeatherRain = weatherIcon("WeatherRain") {
    moveTo(6.347656f, 15.96875f)
    curveTo(5.938469f, 15.896599f, 5.550666f, 16.166984f, 5.478515f, 16.576172f)
    lineTo(5.044922f, 19.039062f)
    curveTo(4.972771f, 19.44825f, 5.243156f, 19.836052f, 5.652344f, 19.908203f)
    curveTo(6.061531f, 19.980354f, 6.449333f, 19.708016f, 6.521484f, 19.298828f)
    lineTo(6.955078f, 16.837891f)
    curveTo(7.0272288f, 16.428703f, 6.7568437f, 16.040901f, 6.347656f, 15.96875f)
    close()
    moveTo(9.3476561f, 15.96875f)
    curveTo(8.9384685f, 15.896599f, 8.5506663f, 16.166984f, 8.4785155f, 16.576172f)
    lineTo(8.0449218f, 19.039062f)
    curveTo(7.9727709f, 19.44825f, 8.243156f, 19.836052f, 8.6523436f, 19.908203f)
    curveTo(9.0615312f, 19.980354f, 9.4493334f, 19.708016f, 9.5214842f, 19.298828f)
    lineTo(9.955078f, 16.837891f)
    curveTo(10.027229f, 16.428703f, 9.7568437f, 16.040901f, 9.3476561f, 15.96875f)
    close()
    moveTo(12.347656f, 15.96875f)
    curveTo(11.938469f, 15.896599f, 11.550666f, 16.166984f, 11.478516f, 16.576172f)
    lineTo(11.044922f, 19.039062f)
    curveTo(10.972771f, 19.44825f, 11.243156f, 19.836052f, 11.652344f, 19.908203f)
    curveTo(12.061531f, 19.980354f, 12.449333f, 19.708016f, 12.521484f, 19.298828f)
    lineTo(12.955078f, 16.837891f)
    curveTo(13.027229f, 16.428703f, 12.756844f, 16.040901f, 12.347656f, 15.96875f)
    close()
    moveTo(15.347656f, 15.96875f)
    curveTo(14.938469f, 15.896599f, 14.550666f, 16.166984f, 14.478516f, 16.576172f)
    lineTo(14.044922f, 19.039062f)
    curveTo(13.972771f, 19.44825f, 14.243156f, 19.836052f, 14.652344f, 19.908203f)
    curveTo(15.061531f, 19.980354f, 15.449333f, 19.708016f, 15.521484f, 19.298828f)
    lineTo(15.955078f, 16.837891f)
    curveTo(16.027229f, 16.428703f, 15.756844f, 16.040901f, 15.347656f, 15.96875f)
    close()
    moveTo(18.347656f, 15.96875f)
    curveTo(17.938469f, 15.896599f, 17.550666f, 16.166984f, 17.478516f, 16.576172f)
    lineTo(17.044922f, 19.039062f)
    curveTo(16.972771f, 19.44825f, 17.243156f, 19.836052f, 17.652344f, 19.908203f)
    curveTo(18.061531f, 19.980354f, 18.449333f, 19.708016f, 18.521484f, 19.298828f)
    lineTo(18.955078f, 16.837891f)
    curveTo(19.027229f, 16.428703f, 18.756844f, 16.040901f, 18.347656f, 15.96875f)
    close()
}

internal val WeatherFog = weatherIcon("WeatherFog") {
        moveTo(9.7558594f, 9.9609375f)
        curveTo(9.2018594f, 9.9609375f, 8.7558594f, 10.406937f, 8.7558594f, 10.960938f)
        curveTo(8.7558594f, 11.514938f, 9.2018594f, 11.960938f, 9.7558594f, 11.960938f)
        lineTo(19.662109f, 11.960938f)
        curveTo(20.216109f, 11.960937f, 20.662109f, 11.514938f, 20.662109f, 10.960938f)
        curveTo(20.662109f, 10.406937f, 20.216109f, 9.9609375f, 19.662109f, 9.9609375f)
        lineTo(9.7558594f, 9.9609375f)
        close()
        moveTo(2.390625f, 12.818359f)
        curveTo(1.836625f, 12.818359f, 1.390625f, 13.264359f, 1.390625f, 13.818359f)
        curveTo(1.390625f, 14.372359f, 1.836625f, 14.818359f, 2.390625f, 14.818359f)
        lineTo(11.5625f, 14.818359f)
        curveTo(12.1165f, 14.818359f, 12.5625f, 14.372359f, 12.5625f, 13.818359f)
        curveTo(12.5625f, 13.264359f, 12.1165f, 12.818359f, 11.5625f, 12.818359f)
        lineTo(2.390625f, 12.818359f)
        close()
        moveTo(14.847656f, 12.818359f)
        curveTo(14.293656f, 12.818359f, 13.847656f, 13.264359f, 13.847656f, 13.818359f)
        curveTo(13.847656f, 14.372359f, 14.293656f, 14.818359f, 14.847656f, 14.818359f)
        lineTo(21.183594f, 14.818359f)
        curveTo(21.737594f, 14.818359f, 22.183594f, 14.372359f, 22.183594f, 13.818359f)
        curveTo(22.183594f, 13.264359f, 21.737594f, 12.818359f, 21.183594f, 12.818359f)
        lineTo(14.847656f, 12.818359f)
        close()
    }
