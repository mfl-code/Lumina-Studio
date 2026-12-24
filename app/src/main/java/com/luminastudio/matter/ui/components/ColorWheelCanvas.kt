package com.luminastudio.matter.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.luminastudio.matter.domain.util.ColorMath
import com.luminastudio.matter.ui.theme.LuminaColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

@Composable
fun ColorWheelCanvas(
    hue: Int,
    saturation: Int,
    brightness: Int,
    isOn: Boolean,
    onColorChange: (hue: Int, saturation: Int, commitFinal: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentHue by rememberUpdatedState(hue)
    val currentSaturation by rememberUpdatedState(saturation)
    val currentOnColorChange by rememberUpdatedState(onColorChange)

    val hueDeg = ColorMath.matterHueToDegrees(hue)
    val satFloat = ColorMath.matterSaturationToFloat(saturation)
    val selectedColor = ColorMath.hsvToColor(hueDeg, satFloat, 1f)

    Box(
        modifier = modifier
            .sizeIn(maxWidth = 300.dp, maxHeight = 300.dp)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val (h, s) = offsetToMatterHueSat(
                            offset = offset,
                            width = size.width.toFloat(),
                            height = size.height.toFloat()
                        )
                        currentOnColorChange(h, s, true)
                    }
                }
                .pointerInput(Unit) {
                    var lastHue = currentHue
                    var lastSat = currentSaturation
                    detectDragGestures(
                        onDragStart = { offset ->
                            val (h, s) = offsetToMatterHueSat(
                                offset = offset,
                                width = size.width.toFloat(),
                                height = size.height.toFloat()
                            )
                            lastHue = h
                            lastSat = s
                            currentOnColorChange(h, s, false)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val (h, s) = offsetToMatterHueSat(
                                offset = change.position,
                                width = size.width.toFloat(),
                                height = size.height.toFloat()
                            )
                            lastHue = h
                            lastSat = s
                            currentOnColorChange(h, s, false)
                        },
                        onDragEnd = {
                            currentOnColorChange(lastHue, lastSat, true)
                        },
                        onDragCancel = {
                            currentOnColorChange(lastHue, lastSat, true)
                        }
                    )
                }
        ) {
            val radius = (min(size.width, size.height) / 2f) * 0.88f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Ambient studio halo behind the wheel reflecting live bulb output
            if (isOn) {
                val auraAlpha = 0.14f + 0.24f * (brightness / 100f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(selectedColor.copy(alpha = auraAlpha), Color.Transparent),
                        center = center,
                        radius = radius * 1.24f
                    ),
                    radius = radius * 1.24f,
                    center = center
                )
            }

            // 360-degree sweep hue spectrum
            val hueStops = listOf(
                Color.Red,
                Color.Yellow,
                Color.Green,
                Color.Cyan,
                Color.Blue,
                Color.Magenta,
                Color.Red
            )
            drawCircle(
                brush = Brush.sweepGradient(colors = hueStops, center = center),
                radius = radius,
                center = center,
                alpha = if (isOn) 1f else 0.35f
            )

            // Radial white saturation blend from center
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color.Transparent),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center,
                alpha = if (isOn) 0.96f else 0.35f
            )

            // Crisp studio rim
            drawCircle(
                color = LuminaColors.HairlineStrong,
                radius = radius,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )

            // Selected hue/saturation thumb puck
            val angleRad = hueDeg * (PI / 180.0)
            val thumbDist = satFloat * radius
            val thumbOffset = Offset(
                x = center.x + (cos(angleRad) * thumbDist).toFloat(),
                y = center.y + (sin(angleRad) * thumbDist).toFloat()
            )

            drawCircle(
                color = Color.Black.copy(alpha = 0.45f),
                radius = 16.dp.toPx(),
                center = thumbOffset
            )
            drawCircle(
                color = selectedColor,
                radius = 13.dp.toPx(),
                center = thumbOffset
            )
            drawCircle(
                color = Color.White,
                radius = 13.dp.toPx(),
                center = thumbOffset,
                style = Stroke(width = 2.5.dp.toPx())
            )
        }
    }
}

private fun offsetToMatterHueSat(offset: Offset, width: Float, height: Float): Pair<Int, Int> {
    val cx = width / 2f
    val cy = height / 2f
    val radius = (min(width, height) / 2f) * 0.88f
    val dx = offset.x - cx
    val dy = offset.y - cy

    val distance = hypot(dx, dy).coerceAtMost(radius)
    val saturation = (distance / radius).coerceIn(0f, 1f)
    val angleDegrees = ((atan2(dy, dx) * 180f / PI.toFloat()) + 360f) % 360f

    return ColorMath.degreesToMatterHue(angleDegrees) to ColorMath.floatToMatterSaturation(saturation)
}
