package com.luminastudio.matter.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luminastudio.matter.domain.model.LightMode
import com.luminastudio.matter.domain.util.ColorMath
import com.luminastudio.matter.ui.theme.LuminaColors

/**
 * Shared radial lamp controls (Color Wheel / Kelvin Temperature Arc + Brightness Bar)
 * used identically for live bulb control and time-of-day schedule editing.
 */
@Composable
fun LightDialControls(
    mode: LightMode,
    hue: Int,
    saturation: Int,
    kelvin: Int,
    brightness: Int,
    isOn: Boolean,
    onModeChange: (LightMode) -> Unit,
    onHueSatChange: (hue: Int, saturation: Int, commitFinal: Boolean) -> Unit,
    onKelvinChange: (kelvin: Int, commitFinal: Boolean) -> Unit,
    onBrightnessChange: (brightness: Int, commitFinal: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val liveColor = ColorMath.resolveDisplayColor(
        mode = mode,
        hue = hue,
        saturation = saturation,
        kelvin = kelvin,
        brightness = brightness,
        isOn = isOn
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(LuminaColors.ObsidianCanvas)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DialModeSegmentButton(
                label = "Color Wheel",
                selected = mode == LightMode.RGB,
                onClick = { onModeChange(LightMode.RGB) },
                modifier = Modifier.weight(1f)
            )
            DialModeSegmentButton(
                label = "Temperature",
                selected = mode == LightMode.KELVIN,
                onClick = { onModeChange(LightMode.KELVIN) },
                modifier = Modifier.weight(1f)
            )
        }

        when (mode) {
            LightMode.RGB -> ColorWheelCanvas(
                hue = hue,
                saturation = saturation,
                brightness = brightness,
                isOn = isOn,
                onColorChange = onHueSatChange
            )
            LightMode.KELVIN -> KelvinArcCanvas(
                kelvin = kelvin,
                brightness = brightness,
                isOn = isOn,
                onKelvinChange = onKelvinChange
            )
        }

        BrightnessBar(
            brightness = brightness,
            accentColor = liveColor,
            isOn = isOn,
            onBrightnessChange = onBrightnessChange
        )
    }
}

@Composable
private fun DialModeSegmentButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) LuminaColors.ElevatedSurface else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) LuminaColors.InkPrimary else LuminaColors.InkSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
