package com.luminastudio.matter.domain.util

import androidx.compose.ui.graphics.Color
import com.luminastudio.matter.domain.model.LightMode
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

object ColorMath {
    const val MIN_KELVIN = 2000
    const val MAX_KELVIN = 6500
    const val MATTER_MAX_HUE_SAT = 254
    const val MATTER_MAX_LEVEL = 254

    fun matterHueToDegrees(hue: Int): Float =
        (hue.coerceIn(0, MATTER_MAX_HUE_SAT) / 254f) * 360f

    fun degreesToMatterHue(degrees: Float): Int {
        val norm = ((degrees % 360f) + 360f) % 360f
        return ((norm / 360f) * 254f).roundToInt().coerceIn(0, MATTER_MAX_HUE_SAT)
    }

    fun matterSaturationToFloat(sat: Int): Float =
        (sat.coerceIn(0, MATTER_MAX_HUE_SAT) / 254f).coerceIn(0f, 1f)

    fun floatToMatterSaturation(sat: Float): Int =
        (sat.coerceIn(0f, 1f) * 254f).roundToInt().coerceIn(0, MATTER_MAX_HUE_SAT)

    fun brightnessPercentToMatterLevel(percent: Int): Int =
        ((percent.coerceIn(1, 100) / 100f) * MATTER_MAX_LEVEL).roundToInt().coerceIn(1, MATTER_MAX_LEVEL)

    fun matterLevelToBrightnessPercent(level: Int): Int =
        ((level.coerceIn(0, MATTER_MAX_LEVEL) / 254f) * 100f).roundToInt().coerceIn(1, 100)

    fun kelvinToMireds(kelvin: Int): Int {
        val clamped = kelvin.coerceIn(MIN_KELVIN, MAX_KELVIN)
        return (1_000_000.0 / clamped).roundToInt().coerceIn(153, 500)
    }

    fun miredsToKelvin(mireds: Int): Int {
        val clamped = mireds.coerceIn(153, 500)
        return (1_000_000.0 / clamped).roundToInt().coerceIn(MIN_KELVIN, MAX_KELVIN)
    }

    fun hsvToColor(hueDegrees: Float, saturation: Float, value: Float = 1f): Color {
        val h = ((hueDegrees % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val androidColor = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
        return Color(androidColor)
    }

    fun kelvinToColor(kelvin: Int): Color {
        val temp = kelvin.coerceIn(MIN_KELVIN, MAX_KELVIN) / 100.0
        val red: Double
        val green: Double
        val blue: Double

        if (temp <= 66.0) {
            red = 255.0
            green = (99.4708025861 * ln(temp) - 161.1195681661).coerceIn(0.0, 255.0)
            blue = if (temp <= 19.0) {
                0.0
            } else {
                (138.5177312231 * ln(temp - 10.0) - 305.0447927307).coerceIn(0.0, 255.0)
            }
        } else {
            red = (329.698727446 * (temp - 60.0).pow(-0.1332047592)).coerceIn(0.0, 255.0)
            green = (288.1221695283 * (temp - 60.0).pow(-0.0755148492)).coerceIn(0.0, 255.0)
            blue = 255.0
        }

        return Color(
            red = (red / 255.0).toFloat(),
            green = (green / 255.0).toFloat(),
            blue = (blue / 255.0).toFloat(),
            alpha = 1f
        )
    }

    fun resolveDisplayColor(
        mode: LightMode,
        hue: Int,
        saturation: Int,
        kelvin: Int,
        brightness: Int = 100,
        isOn: Boolean = true
    ): Color {
        val base = when (mode) {
            LightMode.RGB -> hsvToColor(
                hueDegrees = matterHueToDegrees(hue),
                saturation = matterSaturationToFloat(saturation),
                value = 1f
            )
            LightMode.KELVIN -> kelvinToColor(kelvin)
        }
        if (!isOn) {
            return Color(0xFF2D3442)
        }
        val luminanceScale = (0.35f + 0.65f * (brightness.coerceIn(1, 100) / 100f))
        return Color(
            red = (base.red * luminanceScale).coerceIn(0f, 1f),
            green = (base.green * luminanceScale).coerceIn(0f, 1f),
            blue = (base.blue * luminanceScale).coerceIn(0f, 1f),
            alpha = 1f
        )
    }

    fun toHexString(color: Color): String {
        val r = (color.red * 255f).roundToInt().coerceIn(0, 255)
        val g = (color.green * 255f).roundToInt().coerceIn(0, 255)
        val b = (color.blue * 255f).roundToInt().coerceIn(0, 255)
        return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
    }
}
