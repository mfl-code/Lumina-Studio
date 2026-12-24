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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luminastudio.matter.domain.model.ColorPreset
import com.luminastudio.matter.domain.model.CommissionedBulb
import com.luminastudio.matter.domain.model.LightMode
import com.luminastudio.matter.domain.util.ColorMath
import com.luminastudio.matter.ui.components.LightDialControls
import com.luminastudio.matter.ui.theme.LuminaColors
import com.luminastudio.matter.ui.theme.LuminaIcons
import com.luminastudio.matter.ui.theme.MonoTabularReadout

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
    var editingPreset by remember { mutableStateOf<ColorPreset?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var presetPendingDelete by remember { mutableStateOf<ColorPreset?>(null) }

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
                onClick = {
                    isCreatingNew = true
                    editingPreset = ColorPreset(
                        name = "",
                        mode = selectedBulb?.mode ?: LightMode.RGB,
                        hue = selectedBulb?.hue ?: 24,
                        saturation = selectedBulb?.saturation ?: 210,
                        kelvin = selectedBulb?.kelvin ?: 3000,
                        brightness = selectedBulb?.brightness ?: 75,
                        isBuiltIn = false
                    )
                },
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
                        onEdit = {
                            isCreatingNew = false
                            editingPreset = preset
                        },
                        onDelete = { presetPendingDelete = preset }
                    )
                }
            }
        }
    }

    editingPreset?.let { draft ->
        PresetEditorSheet(
            initial = draft,
            isNew = isCreatingNew,
            onDismiss = { editingPreset = null },
            onSave = { saved ->
                onSavePreset(saved)
                editingPreset = null
            }
        )
    }

    presetPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { presetPendingDelete = null },
            title = { Text("Delete Preset") },
            text = {
                Text("Remove \"${target.name}\" from your color presets?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePreset(target.id)
                        presetPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LuminaColors.StatusOffline,
                        contentColor = LuminaColors.InkPrimary
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { presetPendingDelete = null }) {
                    Text("Cancel")
                }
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
    onEdit: () -> Unit,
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
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = LuminaIcons.Edit,
                        contentDescription = "Edit preset ${preset.name}",
                        tint = LuminaColors.InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(40.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PresetEditorSheet(
    initial: ColorPreset,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ColorPreset) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by rememberSaveable(initial.id) { mutableStateOf(initial.name) }
    var mode by rememberSaveable(initial.id) { mutableStateOf(initial.mode) }
    var hue by rememberSaveable(initial.id) { mutableIntStateOf(initial.hue) }
    var sat by rememberSaveable(initial.id) { mutableIntStateOf(initial.saturation) }
    var kelvin by rememberSaveable(initial.id) { mutableIntStateOf(initial.kelvin) }
    var brightness by rememberSaveable(initial.id) { mutableIntStateOf(initial.brightness) }

    val previewColor = ColorMath.resolveDisplayColor(
        mode = mode,
        hue = hue,
        saturation = sat,
        kelvin = kelvin,
        brightness = brightness,
        isOn = true
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LuminaColors.StudioSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(previewColor)
                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    )
                    Column {
                        Text(
                            text = if (isNew) "New Color Preset" else "Edit Preset",
                            color = LuminaColors.InkPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        val modeLabel = when (mode) {
                            LightMode.RGB -> ColorMath.toHexString(
                                ColorMath.hsvToColor(
                                    ColorMath.matterHueToDegrees(hue),
                                    ColorMath.matterSaturationToFloat(sat)
                                )
                            )
                            LightMode.KELVIN -> "${kelvin}K"
                        }
                        Text(
                            text = "$modeLabel · $brightness%",
                            style = MonoTabularReadout.copy(fontSize = 12.sp, color = LuminaColors.InkSecondary)
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                    Icon(LuminaIcons.Close, contentDescription = "Close", tint = LuminaColors.InkSecondary)
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Preset name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(LuminaColors.ElevatedSurface.copy(alpha = 0.45f))
                    .border(1.dp, LuminaColors.HairlineBorder, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LightDialControls(
                    mode = mode,
                    hue = hue,
                    saturation = sat,
                    kelvin = kelvin,
                    brightness = brightness,
                    isOn = true,
                    onModeChange = { mode = it },
                    onHueSatChange = { h, s, _ ->
                        mode = LightMode.RGB
                        hue = h
                        sat = s
                    },
                    onKelvinChange = { k, _ ->
                        mode = LightMode.KELVIN
                        kelvin = k
                    },
                    onBrightnessChange = { b, _ ->
                        brightness = b
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Cancel", color = LuminaColors.InkPrimary)
                }
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onSave(
                                initial.copy(
                                    name = name.trim(),
                                    mode = mode,
                                    hue = hue,
                                    saturation = sat,
                                    kelvin = kelvin,
                                    brightness = brightness
                                )
                            )
                        }
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LuminaColors.StudioAmber,
                        contentColor = LuminaColors.ObsidianCanvas
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(if (isNew) "Save Preset" else "Update Preset", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
