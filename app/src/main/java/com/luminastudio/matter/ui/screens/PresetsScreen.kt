package com.luminastudio.matter.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.luminastudio.matter.ui.theme.LuminaIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luminastudio.matter.domain.model.ColorPreset
import com.luminastudio.matter.domain.model.CommissionedBulb
import com.luminastudio.matter.domain.model.LightMode
import com.luminastudio.matter.domain.util.ColorMath
import com.luminastudio.matter.ui.theme.LuminaColors
import com.luminastudio.matter.ui.theme.MonoTabularReadout
import kotlin.math.roundToInt

@Composable
fun PresetsScreen(
    presets: List<ColorPreset>,
    selectedBulb: CommissionedBulb?,
    onApplyToSelected: (ColorPreset) -> Unit,
    onApplyToAll: (ColorPreset) -> Unit,
    onSavePreset: (ColorPreset) -> Unit,
    onDeletePreset: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Color Presets",
                    color = LuminaColors.InkPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = selectedBulb?.let { "Applying to ${it.name} or all bulbs" }
                        ?: "Tap any preset to apply",
                    color = LuminaColors.InkSecondary,
                    fontSize = 13.sp
                )
            }

            Button(
                onClick = { showCreateDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = LuminaColors.StudioAmber,
                    contentColor = LuminaColors.ObsidianCanvas
                ),
                modifier = Modifier.height(44.dp)
            ) {
                Icon(LuminaIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Preset", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }

        if (presets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No presets yet. Create a custom lighting preset to save your favorite ambiance.",
                    color = LuminaColors.InkSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 168.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(presets, key = { it.id }) { preset ->
                    PresetCard(
                        preset = preset,
                        hasSelectedBulb = selectedBulb != null,
                        onApplySelected = { onApplyToSelected(preset) },
                        onApplyAll = { onApplyToAll(preset) },
                        onDelete = { onDeletePreset(preset.id) }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateCustomPresetDialog(
            seedBulb = selectedBulb,
            onDismiss = { showCreateDialog = false },
            onSave = { preset ->
                onSavePreset(preset)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun PresetCard(
    preset: ColorPreset,
    hasSelectedBulb: Boolean,
    onApplySelected: () -> Unit,
    onApplyAll: () -> Unit,
    onDelete: () -> Unit
) {
    val swatch = ColorMath.resolveDisplayColor(
        mode = preset.mode,
        hue = preset.hue,
        saturation = preset.saturation,
        kelvin = preset.kelvin,
        brightness = preset.brightness,
        isOn = true
    )
    val specText = when (preset.mode) {
        LightMode.RGB -> ColorMath.toHexString(swatch)
        LightMode.KELVIN -> "${preset.kelvin}K"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LuminaColors.StudioSurface)
            .border(1.dp, LuminaColors.HairlineBorder, RoundedCornerShape(20.dp))
            .clickable(enabled = hasSelectedBulb, onClick = onApplySelected)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(swatch)
            )
            if (!preset.isBuiltIn) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = LuminaIcons.DeleteOutline,
                        contentDescription = "Delete preset ${preset.name}",
                        tint = LuminaColors.InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = preset.name,
                color = LuminaColors.InkPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$specText · ${preset.brightness}%",
                style = MonoTabularReadout.copy(fontSize = 12.sp, color = LuminaColors.InkSecondary)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hasSelectedBulb) {
                Button(
                    onClick = onApplySelected,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LuminaColors.ElevatedSurface,
                        contentColor = LuminaColors.InkPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Text("Apply", fontSize = 12.sp)
                }
            }
            OutlinedButton(
                onClick = onApplyAll,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Text("All Bulbs", fontSize = 12.sp, color = LuminaColors.InkPrimary)
            }
        }
    }
}

@Composable
private fun CreateCustomPresetDialog(
    seedBulb: CommissionedBulb?,
    onDismiss: () -> Unit,
    onSave: (ColorPreset) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(seedBulb?.mode ?: LightMode.RGB) }
    var hue by remember { mutableIntStateOf(seedBulb?.hue ?: 24) }
    var sat by remember { mutableIntStateOf(seedBulb?.saturation ?: 210) }
    var kelvin by remember { mutableIntStateOf(seedBulb?.kelvin ?: 3000) }
    var brightness by remember { mutableIntStateOf(seedBulb?.brightness ?: 75) }

    val previewColor = ColorMath.resolveDisplayColor(mode, hue, sat, kelvin, brightness, true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Custom Preset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(previewColor)
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Preset name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { mode = LightMode.RGB },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "RGB Color",
                            color = if (mode == LightMode.RGB) LuminaColors.StudioAmber else LuminaColors.InkSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = { mode = LightMode.KELVIN },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Kelvin White",
                            color = if (mode == LightMode.KELVIN) LuminaColors.StudioAmber else LuminaColors.InkSecondary
                        )
                    }
                }

                if (mode == LightMode.RGB) {
                    Text(
                        text = "Hue (${ColorMath.matterHueToDegrees(hue).roundToInt()}°)",
                        fontSize = 12.sp,
                        color = LuminaColors.InkSecondary
                    )
                    Slider(
                        value = hue.toFloat(),
                        onValueChange = { hue = it.roundToInt().coerceIn(0, 254) },
                        valueRange = 0f..254f
                    )
                    Text(
                        text = "Saturation (${((sat / 254f) * 100f).roundToInt()}%)",
                        fontSize = 12.sp,
                        color = LuminaColors.InkSecondary
                    )
                    Slider(
                        value = sat.toFloat(),
                        onValueChange = { sat = it.roundToInt().coerceIn(0, 254) },
                        valueRange = 0f..254f
                    )
                } else {
                    Text(
                        text = "Color Temperature (${kelvin}K)",
                        fontSize = 12.sp,
                        color = LuminaColors.InkSecondary
                    )
                    Slider(
                        value = kelvin.toFloat(),
                        onValueChange = {
                            kelvin = ((it / 50f).roundToInt() * 50)
                                .coerceIn(ColorMath.MIN_KELVIN, ColorMath.MAX_KELVIN)
                        },
                        valueRange = ColorMath.MIN_KELVIN.toFloat()..ColorMath.MAX_KELVIN.toFloat()
                    )
                }

                Text(
                    text = "Brightness ($brightness%)",
                    fontSize = 12.sp,
                    color = LuminaColors.InkSecondary
                )
                Slider(
                    value = brightness.toFloat(),
                    onValueChange = { brightness = it.roundToInt().coerceIn(1, 100) },
                    valueRange = 1f..100f
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            ColorPreset(
                                name = name.trim(),
                                mode = mode,
                                hue = hue,
                                saturation = sat,
                                kelvin = kelvin,
                                brightness = brightness,
                                isBuiltIn = false
                            )
                        )
                    }
                },
                enabled = name.isNotBlank()
            ) {
                Text("Save Preset")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
