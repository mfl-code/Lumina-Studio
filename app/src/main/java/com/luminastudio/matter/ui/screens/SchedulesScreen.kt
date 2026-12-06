package com.luminastudio.matter.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.luminastudio.matter.ui.theme.LuminaIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luminastudio.matter.domain.model.CommissionedBulb
import com.luminastudio.matter.domain.model.LightMode
import com.luminastudio.matter.domain.model.LightingSchedule
import com.luminastudio.matter.domain.model.Weekday
import com.luminastudio.matter.domain.util.ColorMath
import com.luminastudio.matter.scheduler.ScheduleCalculator
import com.luminastudio.matter.ui.components.LightDialControls
import com.luminastudio.matter.ui.theme.LuminaColors
import com.luminastudio.matter.ui.theme.MonoTabularReadout
import kotlin.math.roundToInt

@Composable
fun SchedulesScreen(
    schedules: List<LightingSchedule>,
    bulbs: List<CommissionedBulb>,
    onToggleSchedule: (Long, Boolean) -> Unit,
    onSaveSchedule: (LightingSchedule) -> Unit,
    onDeleteSchedule: (Long) -> Unit,
    onRunNow: (LightingSchedule) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingSchedule by remember { mutableStateOf<LightingSchedule?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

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
                    text = "Schedules",
                    color = LuminaColors.InkPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Automated on-device time-of-day transitions",
                    color = LuminaColors.InkSecondary,
                    fontSize = 13.sp
                )
            }

            Button(
                onClick = {
                    isCreatingNew = true
                    editingSchedule = LightingSchedule(
                        name = "Evening Scene",
                        enabled = true,
                        hour = 20,
                        minute = 0,
                        daysMask = Weekday.ALL_DAYS_MASK,
                        targetNodeIds = emptyList(),
                        targetPowerOn = true,
                        mode = LightMode.KELVIN,
                        hue = 24,
                        saturation = 200,
                        kelvin = 2600,
                        brightness = 55,
                        transitionTenthsSec = 50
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
                Text("Add Rule", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }

        DaylightTimelineCard(schedules = schedules)

        if (schedules.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No lighting schedules configured. Tap Add Rule to automate morning wake or evening wind-down.",
                    color = LuminaColors.InkSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(schedules, key = { it.id }) { schedule ->
                    ScheduleRuleCard(
                        schedule = schedule,
                        bulbs = bulbs,
                        onToggle = { enabled -> onToggleSchedule(schedule.id, enabled) },
                        onRunNow = { onRunNow(schedule) },
                        onEdit = {
                            isCreatingNew = false
                            editingSchedule = schedule
                        },
                        onDelete = { onDeleteSchedule(schedule.id) }
                    )
                }
            }
        }
    }

    editingSchedule?.let { draft ->
        ScheduleEditorSheet(
            initial = draft,
            isNew = isCreatingNew,
            bulbs = bulbs,
            onDismiss = { editingSchedule = null },
            onSave = { saved ->
                onSaveSchedule(saved)
                editingSchedule = null
            }
        )
    }
}

@Composable
private fun DaylightTimelineCard(schedules: List<LightingSchedule>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LuminaColors.StudioSurface)
            .border(1.dp, LuminaColors.HairlineBorder, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "24-Hour Lighting Timeline",
            color = LuminaColors.InkSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        ) {
            drawRoundRect(
                color = LuminaColors.ElevatedSurface,
                topLeft = Offset(0f, size.height * 0.28f),
                size = Size(size.width, size.height * 0.44f),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            )

            // Quarter-day ticks
            for (h in listOf(6, 12, 18)) {
                val x = (h / 24f) * size.width
                drawLine(
                    color = LuminaColors.HairlineStrong,
                    start = Offset(x, size.height * 0.2f),
                    end = Offset(x, size.height * 0.8f),
                    strokeWidth = 1.dp.toPx()
                )
            }

            schedules.filter { it.enabled }.forEach { schedule ->
                val minutes = schedule.hour * 60 + schedule.minute
                val x = (minutes / 1440f).coerceIn(0f, 1f) * size.width
                val dotColor = if (!schedule.targetPowerOn) {
                    LuminaColors.InkMuted
                } else {
                    ColorMath.resolveDisplayColor(
                        mode = schedule.mode,
                        hue = schedule.hue,
                        saturation = schedule.saturation,
                        kelvin = schedule.kelvin,
                        brightness = schedule.brightness,
                        isOn = true
                    )
                }
                drawCircle(
                    color = dotColor,
                    radius = 7.dp.toPx(),
                    center = Offset(x.coerceIn(8.dp.toPx(), size.width - 8.dp.toPx()), size.height / 2f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { mark ->
                Text(
                    text = mark,
                    style = MonoTabularReadout.copy(fontSize = 11.sp, color = LuminaColors.InkMuted)
                )
            }
        }
    }
}

@Composable
private fun ScheduleRuleCard(
    schedule: LightingSchedule,
    bulbs: List<CommissionedBulb>,
    onToggle: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val swatch = ColorMath.resolveDisplayColor(
        mode = schedule.mode,
        hue = schedule.hue,
        saturation = schedule.saturation,
        kelvin = schedule.kelvin,
        brightness = schedule.brightness,
        isOn = schedule.targetPowerOn
    )
    val targetLabel = if (schedule.targetNodeIds.isEmpty()) {
        "All bulbs"
    } else {
        val names = bulbs.filter { it.nodeId in schedule.targetNodeIds }.map { it.name }
        if (names.isEmpty()) "${schedule.targetNodeIds.size} bulb(s)" else names.joinToString(", ")
    }
    val lightDetail = if (!schedule.targetPowerOn) {
        "Turn Off"
    } else {
        val modeVal = if (schedule.mode == LightMode.KELVIN) "${schedule.kelvin}K" else ColorMath.toHexString(swatch)
        "$modeVal · ${schedule.brightness}%"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LuminaColors.StudioSurface)
            .border(1.dp, LuminaColors.HairlineBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(swatch)
                )
                Column {
                    Text(
                        text = ScheduleCalculator.formatTime(schedule.hour, schedule.minute),
                        style = MonoTabularReadout.copy(fontSize = 24.sp)
                    )
                    Text(
                        text = schedule.name,
                        color = LuminaColors.InkPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Switch(
                checked = schedule.enabled,
                onCheckedChange = onToggle
            )
        }

        Text(
            text = "${ScheduleCalculator.formatDaysSummary(schedule.daysMask)} · $targetLabel · $lightDetail",
            color = LuminaColors.InkSecondary,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onRunNow,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Icon(LuminaIcons.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Test Now", fontSize = 12.sp, color = LuminaColors.InkPrimary)
            }

            Spacer(modifier = Modifier.weight(1f))

            IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = LuminaIcons.Edit,
                    contentDescription = "Edit schedule",
                    tint = LuminaColors.InkSecondary
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = LuminaIcons.DeleteOutline,
                    contentDescription = "Delete schedule",
                    tint = LuminaColors.InkSecondary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleEditorSheet(
    initial: LightingSchedule,
    isNew: Boolean,
    bulbs: List<CommissionedBulb>,
    onDismiss: () -> Unit,
    onSave: (LightingSchedule) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by rememberSaveable(initial.id) { mutableStateOf(initial.name) }
    var hour by rememberSaveable(initial.id) { mutableIntStateOf(initial.hour) }
    var minute by rememberSaveable(initial.id) { mutableIntStateOf(initial.minute) }
    var daysMask by rememberSaveable(initial.id) { mutableIntStateOf(initial.daysMask) }
    var targetAll by rememberSaveable(initial.id) { mutableStateOf(initial.targetNodeIds.isEmpty()) }
    var selectedIds by rememberSaveable(initial.id) { mutableStateOf(initial.targetNodeIds.toLongArray()) }
    var targetPowerOn by rememberSaveable(initial.id) { mutableStateOf(initial.targetPowerOn) }
    var mode by rememberSaveable(initial.id) { mutableStateOf(initial.mode) }
    var hue by rememberSaveable(initial.id) { mutableIntStateOf(initial.hue) }
    var saturation by rememberSaveable(initial.id) { mutableIntStateOf(initial.saturation) }
    var kelvin by rememberSaveable(initial.id) { mutableIntStateOf(initial.kelvin) }
    var brightness by rememberSaveable(initial.id) { mutableIntStateOf(initial.brightness) }
    var fadeSeconds by rememberSaveable(initial.id) {
        mutableIntStateOf((initial.transitionTenthsSec / 10).coerceIn(0, 30))
    }

    val liveColor = ColorMath.resolveDisplayColor(
        mode = mode,
        hue = hue,
        saturation = saturation,
        kelvin = kelvin,
        brightness = brightness,
        isOn = targetPowerOn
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
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(liveColor)
                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    )
                    Column {
                        Text(
                            text = if (isNew) "New Lighting Schedule" else "Edit Schedule",
                            color = LuminaColors.InkPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        val summary = if (!targetPowerOn) {
                            "${ScheduleCalculator.formatTime(hour, minute)} · Turn Off"
                        } else {
                            val modeLabel = when (mode) {
                                LightMode.RGB -> ColorMath.toHexString(
                                    ColorMath.hsvToColor(
                                        ColorMath.matterHueToDegrees(hue),
                                        ColorMath.matterSaturationToFloat(saturation)
                                    )
                                )
                                LightMode.KELVIN -> "${kelvin}K"
                            }
                            "${ScheduleCalculator.formatTime(hour, minute)} · $modeLabel · $brightness%"
                        }
                        Text(
                            text = summary,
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
                label = { Text("Schedule name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Time stepper
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Time", color = LuminaColors.InkSecondary, fontSize = 13.sp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { hour = (hour + 23) % 24 },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.height(40.dp)
                    ) { Text("-1h", fontSize = 12.sp) }
                    Text(
                        text = ScheduleCalculator.formatTime(hour, minute),
                        style = MonoTabularReadout.copy(fontSize = 18.sp)
                    )
                    OutlinedButton(
                        onClick = { hour = (hour + 1) % 24 },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.height(40.dp)
                    ) { Text("+1h", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { minute = (minute + 15) % 60 },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.height(40.dp)
                    ) { Text("+15m", fontSize = 12.sp) }
                }
            }

            // Weekday selection
            Text("Repeat Days", color = LuminaColors.InkSecondary, fontSize = 13.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Weekday.entries.forEach { day ->
                    val active = (daysMask and day.bit) != 0
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (active) LuminaColors.StudioAmber else LuminaColors.ElevatedSurface
                            )
                            .clickable {
                                daysMask = if (active) daysMask and day.bit.inv() else daysMask or day.bit
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = day.shortLabel,
                            color = if (active) LuminaColors.ObsidianCanvas else LuminaColors.InkPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Target Bulbs
            Text("Target Bulbs", color = LuminaColors.InkSecondary, fontSize = 13.sp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { targetAll = !targetAll }
            ) {
                Checkbox(checked = targetAll, onCheckedChange = { targetAll = it })
                Text("All paired bulbs", fontSize = 13.sp, color = LuminaColors.InkPrimary)
            }
            if (!targetAll) {
                bulbs.forEach { bulb ->
                    val checked = bulb.nodeId in selectedIds
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedIds = if (checked) {
                                    selectedIds.filterNot { it == bulb.nodeId }.toLongArray()
                                } else {
                                    (selectedIds + bulb.nodeId).distinct().toLongArray()
                                }
                            }
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                selectedIds = if (isChecked) {
                                    (selectedIds + bulb.nodeId).distinct().toLongArray()
                                } else {
                                    selectedIds.filterNot { it == bulb.nodeId }.toLongArray()
                                }
                            }
                        )
                        Text(bulb.name, fontSize = 13.sp, color = LuminaColors.InkPrimary)
                    }
                }
            }

            // Action: Turn On / Turn Off
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Turn Bulbs On", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = LuminaColors.InkPrimary)
                Switch(checked = targetPowerOn, onCheckedChange = { targetPowerOn = it })
            }

            if (targetPowerOn) {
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
                        saturation = saturation,
                        kelvin = kelvin,
                        brightness = brightness,
                        isOn = true,
                        onModeChange = { mode = it },
                        onHueSatChange = { h, s, _ ->
                            mode = LightMode.RGB
                            hue = h
                            saturation = s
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

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Fade Transition (${fadeSeconds}s)",
                        fontSize = 12.sp,
                        color = LuminaColors.InkSecondary
                    )
                    Slider(
                        value = fadeSeconds.toFloat(),
                        onValueChange = { fadeSeconds = it.roundToInt().coerceIn(0, 30) },
                        valueRange = 0f..30f
                    )
                }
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
                        val resolvedTargets = if (targetAll) emptyList() else selectedIds.toList()
                        onSave(
                            initial.copy(
                                name = name.trim().ifBlank { "Lighting Schedule" },
                                hour = hour,
                                minute = minute,
                                daysMask = if (daysMask == 0) Weekday.ALL_DAYS_MASK else daysMask,
                                targetNodeIds = resolvedTargets,
                                targetPowerOn = targetPowerOn,
                                mode = mode,
                                hue = hue,
                                saturation = saturation,
                                kelvin = kelvin,
                                brightness = brightness,
                                transitionTenthsSec = fadeSeconds * 10
                            )
                        )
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
                    Text("Save Rule", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
