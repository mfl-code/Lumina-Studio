package com.luminastudio.matter.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.luminastudio.matter.ui.theme.LuminaIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luminastudio.matter.ui.theme.LuminaColors
import com.luminastudio.matter.ui.theme.MonoTabularReadout
import kotlin.math.roundToInt

@Composable
fun BrightnessBar(
    brightness: Int,
    accentColor: Color,
    isOn: Boolean,
    onBrightnessChange: (brightness: Int, commitFinal: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = brightness.coerceIn(1, 100)
    val currentBrightness by rememberUpdatedState(clamped)
    val currentOnBrightnessChange by rememberUpdatedState(onBrightnessChange)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LuminaColors.StudioSurface)
            .border(1.dp, LuminaColors.HairlineBorder, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Brightness",
                color = LuminaColors.InkSecondary,
                fontSize = 13.sp
            )
            Text(
                text = if (isOn) "$clamped%" else "Off · $clamped%",
                style = MonoTabularReadout.copy(
                    fontSize = 15.sp,
                    color = if (isOn) LuminaColors.InkPrimary else LuminaColors.InkMuted
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = { onBrightnessChange((clamped - 5).coerceAtLeast(1), true) },
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LuminaColors.ElevatedSurface)
            ) {
                Icon(
                    imageVector = LuminaIcons.Remove,
                    contentDescription = "Decrease brightness",
                    tint = LuminaColors.InkPrimary
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val pct = ((offset.x / size.width.toFloat()) * 100f)
                                    .roundToInt()
                                    .coerceIn(1, 100)
                                currentOnBrightnessChange(pct, true)
                            }
                        }
                        .pointerInput(Unit) {
                            var lastPct = currentBrightness
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val pct = ((offset.x / size.width.toFloat()) * 100f)
                                        .roundToInt()
                                        .coerceIn(1, 100)
                                    lastPct = pct
                                    currentOnBrightnessChange(pct, false)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pct = ((change.position.x / size.width.toFloat()) * 100f)
                                        .roundToInt()
                                        .coerceIn(1, 100)
                                    lastPct = pct
                                    currentOnBrightnessChange(pct, false)
                                },
                                onDragEnd = {
                                    currentOnBrightnessChange(lastPct, true)
                                },
                                onDragCancel = {
                                    currentOnBrightnessChange(lastPct, true)
                                }
                            )
                        }
                ) {
                    val corner = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                    drawRoundRect(
                        color = LuminaColors.ElevatedSurface,
                        cornerRadius = corner
                    )

                    val fillWidth = (size.width * (clamped / 100f)).coerceAtLeast(12.dp.toPx())
                    val activeTint = if (isOn) accentColor else LuminaColors.InkMuted
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                activeTint.copy(alpha = 0.45f),
                                activeTint.copy(alpha = 0.92f)
                            ),
                            startX = 0f,
                            endX = fillWidth
                        ),
                        topLeft = Offset.Zero,
                        size = Size(fillWidth, size.height),
                        cornerRadius = corner
                    )

                    // Subtle grip line near the fill edge
                    val gripX = (fillWidth - 10.dp.toPx()).coerceAtLeast(8.dp.toPx())
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.85f),
                        topLeft = Offset(gripX, size.height * 0.28f),
                        size = Size(3.dp.toPx(), size.height * 0.44f),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }

            IconButton(
                onClick = { onBrightnessChange((clamped + 5).coerceAtMost(100), true) },
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LuminaColors.ElevatedSurface)
            ) {
                Icon(
                    imageVector = LuminaIcons.Add,
                    contentDescription = "Increase brightness",
                    tint = LuminaColors.InkPrimary
                )
            }
        }
    }
}
