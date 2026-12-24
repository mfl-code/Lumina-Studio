package com.luminastudio.matter.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luminastudio.matter.domain.util.ColorMath
import com.luminastudio.matter.ui.theme.LuminaColors
import com.luminastudio.matter.ui.theme.MonoTabularReadout
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val ARC_START_DEG = 155f
private const val ARC_SWEEP_DEG = 230f

@Composable
fun KelvinArcCanvas(
    kelvin: Int,
    brightness: Int,
    isOn: Boolean,
    onKelvinChange: (kelvin: Int, commitFinal: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = ColorMath.kelvinToColor(kelvin)
    val clampedKelvin = kelvin.coerceIn(ColorMath.MIN_KELVIN, ColorMath.MAX_KELVIN)
    val currentKelvin by rememberUpdatedState(clampedKelvin)
    val currentOnKelvinChange by rememberUpdatedState(onKelvinChange)
    val warmthLabel = when {
        clampedKelvin < 2600 -> "Candlelight"
        clampedKelvin < 3400 -> "Warm White"
        clampedKelvin < 4600 -> "Neutral Studio"
        else -> "Crisp Daylight"
    }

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
                        val k = offsetToKelvin(offset, size.width.toFloat(), size.height.toFloat())
                        currentOnKelvinChange(k, true)
                    }
                }
                .pointerInput(Unit) {
                    var lastKelvin = currentKelvin
                    detectDragGestures(
                        onDragStart = { offset ->
                            val k = offsetToKelvin(offset, size.width.toFloat(), size.height.toFloat())
                            lastKelvin = k
                            currentOnKelvinChange(k, false)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val k = offsetToKelvin(change.position, size.width.toFloat(), size.height.toFloat())
                            lastKelvin = k
                            currentOnKelvinChange(k, false)
                        },
                        onDragEnd = {
                            currentOnKelvinChange(lastKelvin, true)
                        },
                        onDragCancel = {
                            currentOnKelvinChange(lastKelvin, true)
                        }
                    )
                }
        ) {
            val strokeWidth = 28.dp.toPx()
            val radius = (min(size.width, size.height) / 2f) - strokeWidth * 1.1f
            val center = Offset(size.width / 2f, size.height / 2f)
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            // Center ambient glow
            if (isOn) {
                val auraAlpha = 0.16f + 0.24f * (brightness / 100f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(activeColor.copy(alpha = auraAlpha), Color.Transparent),
                        center = center,
                        radius = radius * 0.92f
                    ),
                    radius = radius * 0.92f,
                    center = center
                )
            }

            // Track background
            drawArc(
                color = LuminaColors.ElevatedSurface,
                startAngle = ARC_START_DEG,
                sweepAngle = ARC_SWEEP_DEG,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Segmented Planckian spectrum along the arc
            val steps = 40
            val stepSweep = ARC_SWEEP_DEG / steps
            for (i in 0 until steps) {
                val fraction = i.toFloat() / steps
                val k = ColorMath.MIN_KELVIN + ((ColorMath.MAX_KELVIN - ColorMath.MIN_KELVIN) * fraction).roundToInt()
                val segColor = ColorMath.kelvinToColor(k)
                drawArc(
                    color = segColor.copy(alpha = if (isOn) 0.95f else 0.35f),
                    startAngle = ARC_START_DEG + i * stepSweep,
                    sweepAngle = stepSweep + 1.2f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth * 0.78f, cap = StrokeCap.Round)
                )
            }

            // Thumb position along arc
            val progress = (clampedKelvin - ColorMath.MIN_KELVIN).toFloat() /
                (ColorMath.MAX_KELVIN - ColorMath.MIN_KELVIN).toFloat()
            val angleDeg = ARC_START_DEG + progress * ARC_SWEEP_DEG
            val angleRad = angleDeg * (PI / 180.0)
            val thumbCenter = Offset(
                x = center.x + (cos(angleRad) * radius).toFloat(),
                y = center.y + (sin(angleRad) * radius).toFloat()
            )

            drawCircle(
                color = Color.Black.copy(alpha = 0.5f),
                radius = 17.dp.toPx(),
                center = thumbCenter
            )
            drawCircle(
                color = activeColor,
                radius = 14.dp.toPx(),
                center = thumbCenter
            )
            drawCircle(
                color = Color.White,
                radius = 14.dp.toPx(),
                center = thumbCenter,
                style = Stroke(width = 2.5.dp.toPx())
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${clampedKelvin}K",
                style = MonoTabularReadout.copy(fontSize = 30.sp)
            )
            Text(
                text = warmthLabel,
                color = LuminaColors.InkSecondary,
                fontSize = 13.sp
            )
        }
    }
}

private fun offsetToKelvin(offset: Offset, width: Float, height: Float): Int {
    val cx = width / 2f
    val cy = height / 2f
    val rawDeg = ((atan2(offset.y - cy, offset.x - cx) * 180f / PI.toFloat()) + 360f) % 360f

    // Unwrap relative to ARC_START_DEG (155°..385°)
    val unwrapped = if (rawDeg < 90f) rawDeg + 360f else rawDeg
    val clamped = unwrapped.coerceIn(ARC_START_DEG, ARC_START_DEG + ARC_SWEEP_DEG)
    val fraction = ((clamped - ARC_START_DEG) / ARC_SWEEP_DEG).coerceIn(0f, 1f)
    val rawKelvin = ColorMath.MIN_KELVIN + ((ColorMath.MAX_KELVIN - ColorMath.MIN_KELVIN) * fraction).roundToInt()
    // Snap cleanly to 50K increments for crisp tactile readouts
    return ((rawKelvin / 50f).roundToInt() * 50).coerceIn(ColorMath.MIN_KELVIN, ColorMath.MAX_KELVIN)
}
