package com.pixel.timedaod.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixel.timedaod.data.AodConfig
import com.pixel.timedaod.data.AodEventLogEntry
import com.pixel.timedaod.data.AodMode
import com.pixel.timedaod.data.AodPreferences
import com.pixel.timedaod.data.AodRuntimeState
import com.pixel.timedaod.data.RestoreBehavior
import com.pixel.timedaod.data.ServicePhase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class AodUiSnapshot(
    val config: AodConfig,
    val runtime: AodRuntimeState,
    val eventLog: List<AodEventLogEntry>,
    val systemAodObserved: Boolean?,
    val systemDozeEnabled: Boolean?,
    val hasWriteSecureSettings: Boolean,
    val isIgnoringBatteryOpt: Boolean,
    val hasPostNotifications: Boolean,
    val canScheduleExactAlarms: Boolean,
    val isPixelDevice: Boolean,
    val deviceSummary: String,
    val adbGrantCommand: String,
    val wirelessShellCommand: String,
    val canRequestAddTile: Boolean
)

@Composable
fun AodPulseScreen(
    ui: AodUiSnapshot,
    snackbarHostState: SnackbarHostState,
    onToggleEnabled: (Boolean) -> Unit,
    onDurationChange: (Int) -> Unit,
    onModeChange: (AodMode) -> Unit,
    onKeepOnChargingChange: (Boolean) -> Unit,
    onPauseBatterySaverChange: (Boolean) -> Unit,
    onPocketOffChange: (Boolean) -> Unit,
    onStartOnBootChange: (Boolean) -> Unit,
    onRestoreBehaviorChange: (RestoreBehavior) -> Unit,
    onCopyCommand: (String, String) -> Unit,
    onRequestBatteryOptExemption: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenDisplaySettings: () -> Unit,
    onRequestAddTile: () -> Unit,
    onTestTimer: () -> Unit,
    onClearLog: () -> Unit
) {
    val allCoreReady = ui.hasWriteSecureSettings && ui.isIgnoringBatteryOpt && ui.hasPostNotifications
    var setupExpanded by remember(ui.hasWriteSecureSettings) {
        mutableStateOf(!ui.hasWriteSecureSettings)
    }
    var logExpanded by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HeaderSection(
                    isPixelDevice = ui.isPixelDevice,
                    deviceSummary = ui.deviceSummary
                )
            }

            item {
                HeroStatusCard(
                    ui = ui,
                    onToggleEnabled = onToggleEnabled
                )
            }

            if (!ui.hasWriteSecureSettings) {
                item {
                    PermissionSetupCard(
                        ui = ui,
                        expanded = true,
                        onToggleExpanded = { setupExpanded = !setupExpanded },
                        onCopyCommand = onCopyCommand,
                        onRequestBatteryOptExemption = onRequestBatteryOptExemption,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                        onRequestAddTile = onRequestAddTile
                    )
                }
            }

            item {
                DurationCard(
                    durationSeconds = ui.config.durationSeconds,
                    isActive = ui.config.enabled && ui.hasWriteSecureSettings,
                    countdownRemaining = ui.runtime.countdownRemainingSeconds,
                    onDurationChange = onDurationChange,
                    onTestTimer = onTestTimer
                )
            }

            item {
                BehaviorSettingsCard(
                    config = ui.config,
                    onModeChange = onModeChange,
                    onKeepOnChargingChange = onKeepOnChargingChange,
                    onPauseBatterySaverChange = onPauseBatterySaverChange,
                    onPocketOffChange = onPocketOffChange,
                    onStartOnBootChange = onStartOnBootChange,
                    onRestoreBehaviorChange = onRestoreBehaviorChange,
                    onOpenDisplaySettings = onOpenDisplaySettings
                )
            }

            if (ui.hasWriteSecureSettings) {
                item {
                    PermissionSetupCard(
                        ui = ui,
                        expanded = setupExpanded || !allCoreReady,
                        onToggleExpanded = { setupExpanded = !setupExpanded },
                        onCopyCommand = onCopyCommand,
                        onRequestBatteryOptExemption = onRequestBatteryOptExemption,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                        onRequestAddTile = onRequestAddTile
                    )
                }
            }

            item {
                EventLogCard(
                    entries = ui.eventLog,
                    expanded = logExpanded,
                    onToggleExpanded = { logExpanded = !logExpanded },
                    onClearLog = onClearLog
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun HeaderSection(
    isPixelDevice: Boolean,
    deviceSummary: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.secondaryContainer
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "AOD Pulse",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = if (isPixelDevice) deviceSummary else "$deviceSummary · Compatible mode",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroStatusCard(
    ui: AodUiSnapshot,
    onToggleEnabled: (Boolean) -> Unit
) {
    val active = ui.config.enabled && ui.hasWriteSecureSettings
    val accent by animateColorAsState(
        targetValue = when {
            !ui.hasWriteSecureSettings -> MaterialTheme.colorScheme.tertiary
            ui.runtime.phase == ServicePhase.COUNTDOWN_ACTIVE -> MaterialTheme.colorScheme.primary
            active -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(250),
        label = "statusAccent"
    )

    val headline = when {
        !ui.hasWriteSecureSettings -> "One-time ADB setup needed"
        !ui.config.enabled -> "Timed AOD is off"
        ui.runtime.phase == ServicePhase.COUNTDOWN_ACTIVE ->
            "AOD turning off in ${ui.runtime.countdownRemainingSeconds ?: ui.config.durationSeconds}s"
        ui.runtime.phase == ServicePhase.KEPT_ON_CHARGING -> "AOD kept on while charging"
        ui.runtime.phase == ServicePhase.PAUSED_BATTERY_SAVER -> "Paused for Battery Saver"
        ui.runtime.phase == ServicePhase.AOD_TURNED_OFF_WAITING_UNLOCK ->
            "AOD off until next unlock"
        else -> "Armed · ${ui.config.durationSeconds}s on lock"
    }

    val subtext = when {
        !ui.hasWriteSecureSettings ->
            "Grant WRITE_SECURE_SETTINGS once so AOD Pulse can override Pixel's Always-On Display."
        !ui.config.enabled ->
            "Turn on to show Pixel's native AOD briefly after locking, then turn the screen fully off."
        ui.config.mode == AodMode.PRE_ARMED ->
            "Pre-Armed mode keeps AOD ready for a smooth lock transition with zero flicker."
        else ->
            "Flip on Lock mode keeps System AOD off while unlocked and switches it on at lock."
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (active) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (active) "ACTIVE" else if (!ui.hasWriteSecureSettings) "SETUP" else "PAUSED",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }

                Switch(
                    checked = ui.config.enabled && ui.hasWriteSecureSettings,
                    onCheckedChange = onToggleEnabled,
                    enabled = ui.hasWriteSecureSettings
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = headline,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtext,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    label = "doze_always_on",
                    value = when (ui.systemAodObserved) {
                        true -> "ON (1)"
                        false -> "OFF (0)"
                        null -> "Unknown"
                    },
                    highlighted = ui.systemAodObserved == true
                )
                StatusPill(
                    label = "Ambient",
                    value = when (ui.systemDozeEnabled) {
                        true -> "ON"
                        false -> "OFF"
                        null -> "Default"
                    },
                    highlighted = ui.systemDozeEnabled != false
                )
                StatusPill(
                    label = "Mode",
                    value = ui.config.mode.shortLabel,
                    highlighted = false
                )
            }
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    value: String,
    highlighted: Boolean
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$label: ",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DurationCard(
    durationSeconds: Int,
    isActive: Boolean,
    countdownRemaining: Int?,
    onDurationChange: (Int) -> Unit,
    onTestTimer: () -> Unit
) {
    val presets = listOf(5, 10, 15, 30, 60)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Display duration after lock",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${durationSeconds}s",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { sec ->
                    FilterChip(
                        selected = durationSeconds == sec,
                        onClick = { onDurationChange(sec) },
                        label = {
                            Text(
                                text = if (sec == 10) "10s (Xiaomi)" else "${sec}s",
                                fontWeight = if (durationSeconds == sec) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Slider(
                value = durationSeconds.toFloat(),
                onValueChange = { onDurationChange(it.roundToInt()) },
                valueRange = AodPreferences.MIN_DURATION_SECONDS.toFloat()..AodPreferences.MAX_DURATION_SECONDS.toFloat(),
                steps = AodPreferences.MAX_DURATION_SECONDS - AodPreferences.MIN_DURATION_SECONDS - 1
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${AodPreferences.MIN_DURATION_SECONDS}s",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${AodPreferences.MAX_DURATION_SECONDS}s",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onTestTimer,
                enabled = isActive,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (countdownRemaining != null) {
                        "Testing · ${countdownRemaining}s left"
                    } else {
                        "Test ${durationSeconds}s timer on system AOD"
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BehaviorSettingsCard(
    config: AodConfig,
    onModeChange: (AodMode) -> Unit,
    onKeepOnChargingChange: (Boolean) -> Unit,
    onPauseBatterySaverChange: (Boolean) -> Unit,
    onPocketOffChange: (Boolean) -> Unit,
    onStartOnBootChange: (Boolean) -> Unit,
    onRestoreBehaviorChange: (RestoreBehavior) -> Unit,
    onOpenDisplaySettings: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Pixel behavior",
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = onOpenDisplaySettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Display settings")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Override strategy",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                AodMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = config.mode == mode,
                        onClick = { onModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = AodMode.entries.size
                        )
                    ) {
                        Text(mode.shortLabel)
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (config.mode == AodMode.PRE_ARMED) {
                    "Best for Pixel: keeps doze_always_on ready while unlocked so locking smoothly enters native AOD, then turns it off after the timer."
                } else {
                    "Experimental: keeps doze_always_on off while unlocked and flips it on at lock. May not wake AOD on all Pixel Android versions."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            ToggleRow(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Keep AOD on while charging",
                subtitle = "Disable the timer when plugged in or on a Pixel Stand",
                checked = config.keepOnWhileCharging,
                onCheckedChange = onKeepOnChargingChange
            )
            ToggleRow(
                icon = Icons.Rounded.BatterySaver,
                title = "Pause in Battery Saver",
                subtitle = "Keep AOD completely off when Battery Saver is active",
                checked = config.pauseInBatterySaver,
                onCheckedChange = onPauseBatterySaverChange
            )
            ToggleRow(
                icon = Icons.Rounded.PhonelinkLock,
                title = "Pocket detection",
                subtitle = "Turn AOD off immediately if proximity sensor is covered",
                checked = config.turnOffInPocket,
                onCheckedChange = onPocketOffChange
            )
            ToggleRow(
                icon = Icons.Rounded.PowerSettingsNew,
                title = "Start after reboot",
                subtitle = "Automatically resume AOD Pulse when your Pixel restarts",
                checked = config.startOnBoot,
                onCheckedChange = onStartOnBootChange
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "When AOD Pulse is turned off",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RestoreBehavior.entries.forEach { behavior ->
                    val selected = config.restoreBehavior == behavior
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .clickable { onRestoreBehaviorChange(behavior) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (selected) 5.dp else 1.5.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                    shape = CircleShape
                                )
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = behavior.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionSetupCard(
    ui: AodUiSnapshot,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onCopyCommand: (String, String) -> Unit,
    onRequestBatteryOptExemption: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onRequestAddTile: () -> Unit
) {
    val needsAttention = !ui.hasWriteSecureSettings || !ui.isIgnoringBatteryOpt || !ui.hasPostNotifications

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (!ui.hasWriteSecureSettings) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (needsAttention) Icons.Rounded.WarningAmber else Icons.Rounded.Security,
                    contentDescription = null,
                    tint = if (needsAttention) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (!ui.hasWriteSecureSettings) {
                        "Setup & ADB Permission"
                    } else {
                        "Permissions & Pixel Tile"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PermissionRow(
                        title = "WRITE_SECURE_SETTINGS",
                        granted = ui.hasWriteSecureSettings,
                        description = "Required once to toggle Pixel's doze_always_on setting without root."
                    )

                    if (!ui.hasWriteSecureSettings) {
                        CommandCopyBox(
                            label = "From PC via USB / ADB",
                            command = ui.adbGrantCommand,
                            onCopy = { onCopyCommand("ADB command", ui.adbGrantCommand) }
                        )
                        CommandCopyBox(
                            label = "On-device (Shizuku / LADB / Termux shell)",
                            command = ui.wirelessShellCommand,
                            onCopy = { onCopyCommand("Shell command", ui.wirelessShellCommand) }
                        )
                        Text(
                            text = "Tip: Enable Developer Options → USB debugging on your Pixel, run the command once, and return to this app. It persists across updates and reboots.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    PermissionActionRow(
                        title = "Unrestricted battery usage",
                        granted = ui.isIgnoringBatteryOpt,
                        description = "Prevents Pixel from stopping the lock-screen listener.",
                        actionLabel = "Allow",
                        onAction = onRequestBatteryOptExemption
                    )

                    PermissionActionRow(
                        title = "Service notification",
                        granted = ui.hasPostNotifications,
                        description = "Shows a quiet notification with a one-tap Turn off action.",
                        actionLabel = "Grant",
                        onAction = onRequestNotificationPermission
                    )

                    PermissionActionRow(
                        title = "Exact alarms (optional)",
                        granted = ui.canScheduleExactAlarms,
                        description = "Improves backup cutoff accuracy for 30s–60s durations.",
                        actionLabel = "Open",
                        onAction = onOpenExactAlarmSettings
                    )

                    if (ui.canRequestAddTile) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        Button(
                            onClick = onRequestAddTile,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DashboardCustomize,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Add AOD Pulse Quick Settings Tile")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = "$title · ${if (granted) "Granted" else "Required"}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PermissionActionRow(
    title: String,
    granted: Boolean,
    description: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.NotificationsActive,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!granted) {
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun CommandCopyBox(
    label: String,
    command: String,
    onCopy: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.background)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp)
                )
                .clickable(onClick = onCopy)
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = command,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copy command",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun EventLogCard(
    entries: List<AodEventLogEntry>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onClearLog: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Recent activity (${entries.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    if (entries.isEmpty()) {
                        Text(
                            text = "No transitions recorded yet. Lock your Pixel or tap Test timer to see live events.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        entries.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = formatter.format(Date(entry.timestampMillis)),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (entry.detail.isNotBlank()) {
                                        Text(
                                            text = entry.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onClearLog) {
                                Text("Clear log")
                            }
                        }
                    }
                }
            }
        }
    }
}
