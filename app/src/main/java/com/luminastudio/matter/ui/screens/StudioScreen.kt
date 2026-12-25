package com.luminastudio.matter.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.luminastudio.matter.ui.theme.LuminaIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.luminastudio.matter.ui.theme.MonoTabularReadout
import com.luminastudio.matter.ui.viewmodel.StudioUiState

@Composable
fun StudioScreen(
    state: StudioUiState,
    onSelectBulb: (Long) -> Unit,
    onTogglePower: (Long, Boolean) -> Unit,
    onToggleAll: (Boolean) -> Unit,
    onModeChange: (Long, LightMode) -> Unit,
    onHueSatChange: (Long, Int, Int, Boolean) -> Unit,
    onKelvinChange: (Long, Int, Boolean) -> Unit,
    onBrightnessChange: (Long, Int, Boolean) -> Unit,
    onApplyPreset: (ColorPreset) -> Unit,
    onSaveCurrentPreset: (String) -> Unit,
    onRenameBulb: (Long, String) -> Unit,
    onRemoveBulb: (Long) -> Unit,
    onOpenPairing: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var bulbPendingRename by remember { mutableStateOf<CommissionedBulb?>(null) }

    if (state.bulbs.isEmpty()) {
        EmptyBulbsState(onOpenPairing = onOpenPairing, modifier = modifier)
        return
    }

    val activeBulb = state.selectedBulb ?: state.bulbs.first()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 760.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                BulbRosterSection(
                    bulbs = state.bulbs,
                    selectedNodeId = activeBulb.nodeId,
                    onSelectBulb = onSelectBulb,
                    onTogglePower = onTogglePower,
                    onToggleAll = onToggleAll,
                    onRenameRequest = { bulbPendingRename = it },
                    onRemoveBulb = onRemoveBulb,
                    onOpenPairing = onOpenPairing,
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxSize()
                )

                ActiveBulbDialPanel(
                    bulb = activeBulb,
                    presets = state.presets,
                    onTogglePower = { onTogglePower(activeBulb.nodeId, !activeBulb.isOn) },
                    onModeChange = { onModeChange(activeBulb.nodeId, it) },
                    onHueSatChange = { h, s, final -> onHueSatChange(activeBulb.nodeId, h, s, final) },
                    onKelvinChange = { k, final -> onKelvinChange(activeBulb.nodeId, k, final) },
                    onBrightnessChange = { b, final -> onBrightnessChange(activeBulb.nodeId, b, final) },
                    onApplyPreset = onApplyPreset,
                    onSavePresetClick = { showSavePresetDialog = true },
                    modifier = Modifier
                        .weight(0.58f)
                        .verticalScroll(rememberScrollState())
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    ActiveBulbDialPanel(
                        bulb = activeBulb,
                        presets = state.presets,
                        onTogglePower = { onTogglePower(activeBulb.nodeId, !activeBulb.isOn) },
                        onModeChange = { onModeChange(activeBulb.nodeId, it) },
                        onHueSatChange = { h, s, final -> onHueSatChange(activeBulb.nodeId, h, s, final) },
                        onKelvinChange = { k, final -> onKelvinChange(activeBulb.nodeId, k, final) },
                        onBrightnessChange = { b, final -> onBrightnessChange(activeBulb.nodeId, b, final) },
                        onApplyPreset = onApplyPreset,
                        onSavePresetClick = { showSavePresetDialog = true }
                    )
                }

                item {
                    RosterHeaderRow(
                        bulbs = state.bulbs,
                        onToggleAll = onToggleAll,
                        onOpenPairing = onOpenPairing
                    )
                }

                items(state.bulbs, key = { it.nodeId }) { bulb ->
                    BulbListRow(
                        bulb = bulb,
                        isSelected = bulb.nodeId == activeBulb.nodeId,
                        onSelect = { onSelectBulb(bulb.nodeId) },
                        onTogglePower = { onTogglePower(bulb.nodeId, !bulb.isOn) },
                        onRenameRequest = { bulbPendingRename = bulb },
                        onRemove = { onRemoveBulb(bulb.nodeId) }
                    )
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }

    if (showSavePresetDialog) {
        SavePresetNameDialog(
            onDismiss = { showSavePresetDialog = false },
            onSave = { name ->
                onSaveCurrentPreset(name)
                showSavePresetDialog = false
            }
        )
    }

    bulbPendingRename?.let { target ->
        RenameBulbDialog(
            initialName = target.name,
            onDismiss = { bulbPendingRename = null },
            onConfirm = { newName ->
                onRenameBulb(target.nodeId, newName)
                bulbPendingRename = null
            }
        )
    }
}

@Composable
private fun ActiveBulbDialPanel(
    bulb: CommissionedBulb,
    presets: List<ColorPreset>,
    onTogglePower: () -> Unit,
    onModeChange: (LightMode) -> Unit,
    onHueSatChange: (Int, Int, Boolean) -> Unit,
    onKelvinChange: (Int, Boolean) -> Unit,
    onBrightnessChange: (Int, Boolean) -> Unit,
    onApplyPreset: (ColorPreset) -> Unit,
    onSavePresetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liveColor = ColorMath.resolveDisplayColor(
        mode = bulb.mode,
        hue = bulb.hue,
        saturation = bulb.saturation,
        kelvin = bulb.kelvin,
        brightness = bulb.brightness,
        isOn = bulb.isOn
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        if (bulb.isOn) liveColor.copy(alpha = 0.14f) else LuminaColors.StudioSurface,
                        LuminaColors.StudioSurface
                    )
                )
            )
            .border(1.dp, LuminaColors.HairlineBorder, RoundedCornerShape(24.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Active bulb header + power button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(liveColor)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                )
                Column {
                    Text(
                        text = bulb.name,
                        color = LuminaColors.InkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val modeText = when (bulb.mode) {
                        LightMode.RGB -> ColorMath.toHexString(
                            ColorMath.hsvToColor(
                                ColorMath.matterHueToDegrees(bulb.hue),
                                ColorMath.matterSaturationToFloat(bulb.saturation)
                            )
                        )
                        LightMode.KELVIN -> "${bulb.kelvin}K"
                    }
                    val transportLabel = if (!bulb.isReachable) {
                        "Unreachable"
                    } else if (bulb.isSimulated) {
                        "Local Demo"
                    } else {
                        "Matter Wi-Fi"
                    }
                    Text(
                        text = "${if (bulb.isOn) "On" else "Off"} · $modeText · ${bulb.brightness}% · $transportLabel",
                        color = LuminaColors.InkSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onTogglePower,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (bulb.isOn) liveColor.copy(alpha = 0.25f)
                        else LuminaColors.ElevatedSurface
                    )
                    .border(
                        1.dp,
                        if (bulb.isOn) liveColor.copy(alpha = 0.6f) else LuminaColors.HairlineBorder,
                        CircleShape
                    )
            ) {
                Icon(
                    imageVector = LuminaIcons.PowerSettingsNew,
                    contentDescription = if (bulb.isOn) "Turn bulb off" else "Turn bulb on",
                    tint = if (bulb.isOn) LuminaColors.InkPrimary else LuminaColors.InkSecondary
                )
            }
        }

        if (!bulb.isReachable) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(LuminaColors.StatusOffline.copy(alpha = 0.12f))
                    .border(1.dp, LuminaColors.StatusOffline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = LuminaIcons.ErrorOutline,
                    contentDescription = null,
                    tint = LuminaColors.StatusOffline,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Couldn't reach this bulb. Check that its power is on and it's on Wi-Fi — its color in the app is unchanged.",
                    color = LuminaColors.InkPrimary,
                    fontSize = 12.sp
                )
            }
        }

        LightDialControls(
            mode = bulb.mode,
            hue = bulb.hue,
            saturation = bulb.saturation,
            kelvin = bulb.kelvin,
            brightness = bulb.brightness,
            isOn = bulb.isOn,
            onModeChange = onModeChange,
            onHueSatChange = onHueSatChange,
            onKelvinChange = onKelvinChange,
            onBrightnessChange = onBrightnessChange
        )

        // Quick Presets Strip
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick Presets",
                    color = LuminaColors.InkSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                TextButton(
                    onClick = onSavePresetClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = LuminaIcons.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = LuminaColors.StudioAmber
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Save Current",
                        color = LuminaColors.StudioAmber,
                        fontSize = 13.sp
                    )
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(presets, key = { it.id }) { preset ->
                    val swatch = ColorMath.resolveDisplayColor(
                        mode = preset.mode,
                        hue = preset.hue,
                        saturation = preset.saturation,
                        kelvin = preset.kelvin,
                        brightness = preset.brightness,
                        isOn = true
                    )
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(LuminaColors.ElevatedSurface)
                            .border(1.dp, LuminaColors.HairlineBorder, RoundedCornerShape(14.dp))
                            .clickable { onApplyPreset(preset) }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(swatch)
                        )
                        Text(
                            text = preset.name,
                            color = LuminaColors.InkPrimary,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BulbRosterSection(
    bulbs: List<CommissionedBulb>,
    selectedNodeId: Long,
    onSelectBulb: (Long) -> Unit,
    onTogglePower: (Long, Boolean) -> Unit,
    onToggleAll: (Boolean) -> Unit,
    onRenameRequest: (CommissionedBulb) -> Unit,
    onRemoveBulb: (Long) -> Unit,
    onOpenPairing: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RosterHeaderRow(
            bulbs = bulbs,
            onToggleAll = onToggleAll,
            onOpenPairing = onOpenPairing
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(bulbs, key = { it.nodeId }) { bulb ->
                BulbListRow(
                    bulb = bulb,
                    isSelected = bulb.nodeId == selectedNodeId,
                    onSelect = { onSelectBulb(bulb.nodeId) },
                    onTogglePower = { onTogglePower(bulb.nodeId, !bulb.isOn) },
                    onRenameRequest = { onRenameRequest(bulb) },
                    onRemove = { onRemoveBulb(bulb.nodeId) }
                )
            }
        }
    }
}

@Composable
private fun RosterHeaderRow(
    bulbs: List<CommissionedBulb>,
    onToggleAll: (Boolean) -> Unit,
    onOpenPairing: () -> Unit
) {
    val anyOn = bulbs.any { it.isOn }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Bulbs (${bulbs.size})",
            color = LuminaColors.InkPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onToggleAll(!anyOn) },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Text(
                    text = if (anyOn) "All Off" else "All On",
                    color = LuminaColors.InkPrimary,
                    fontSize = 13.sp
                )
            }
            Button(
                onClick = onOpenPairing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LuminaColors.StudioAmber,
                    contentColor = LuminaColors.ObsidianCanvas
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Icon(LuminaIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Pair", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun BulbListRow(
    bulb: CommissionedBulb,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onTogglePower: () -> Unit,
    onRenameRequest: () -> Unit,
    onRemove: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val swatch = ColorMath.resolveDisplayColor(
        mode = bulb.mode,
        hue = bulb.hue,
        saturation = bulb.saturation,
        kelvin = bulb.kelvin,
        brightness = bulb.brightness,
        isOn = bulb.isOn
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (isSelected) LuminaColors.ElevatedSurface else LuminaColors.StudioSurface)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) LuminaColors.StudioAmber.copy(alpha = 0.7f) else LuminaColors.HairlineBorder,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(swatch.copy(alpha = if (bulb.isOn) 0.25f else 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = LuminaIcons.Lightbulb,
                contentDescription = null,
                tint = if (bulb.isOn) swatch else LuminaColors.InkMuted,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bulb.name,
                color = LuminaColors.InkPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val detail = when (bulb.mode) {
                LightMode.RGB -> ColorMath.toHexString(swatch)
                LightMode.KELVIN -> "${bulb.kelvin}K"
            }
            val reachText = if (!bulb.isReachable) "Unreachable" else if (bulb.isSimulated) "Demo" else "Matter Wi-Fi"
            Text(
                text = "$detail · ${bulb.brightness}% · $reachText",
                style = MonoTabularReadout.copy(fontSize = 12.sp, color = LuminaColors.InkSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onTogglePower,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    if (bulb.isOn) swatch.copy(alpha = 0.24f) else LuminaColors.ObsidianCanvas
                )
        ) {
            Icon(
                imageVector = LuminaIcons.PowerSettingsNew,
                contentDescription = if (bulb.isOn) "Turn off ${bulb.name}" else "Turn on ${bulb.name}",
                tint = if (bulb.isOn) LuminaColors.InkPrimary else LuminaColors.InkMuted,
                modifier = Modifier.size(20.dp)
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = LuminaIcons.MoreVert,
                    contentDescription = "Bulb options",
                    tint = LuminaColors.InkSecondary
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Rename") },
                    leadingIcon = { Icon(LuminaIcons.Edit, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onRenameRequest()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Unpair & Remove") },
                    leadingIcon = { Icon(LuminaIcons.DeleteOutline, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onRemove()
                    }
                )
            }
        }
    }
}

@Composable
private fun EmptyBulbsState(
    onOpenPairing: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = LuminaIcons.Lightbulb,
            contentDescription = null,
            tint = LuminaColors.StudioAmber,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "No Smart Bulbs Paired",
            color = LuminaColors.InkPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Pair a Matter Wi-Fi bulb locally via QR or pairing code, or add a local demo bulb to explore controls.",
            color = LuminaColors.InkSecondary,
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onOpenPairing,
            colors = ButtonDefaults.buttonColors(
                containerColor = LuminaColors.StudioAmber,
                contentColor = LuminaColors.ObsidianCanvas
            ),
            modifier = Modifier.height(48.dp)
        ) {
            Text("Pair Matter Bulb", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SavePresetNameDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Color Preset") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Preset name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name) },
                enabled = name.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun RenameBulbDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Bulb") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Bulb name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (text.isNotBlank()) onConfirm(text) },
                enabled = text.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
