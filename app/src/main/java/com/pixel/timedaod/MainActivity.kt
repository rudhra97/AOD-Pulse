package com.pixel.timedaod

import android.Manifest
import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.pixel.timedaod.data.AodStatusBus
import com.pixel.timedaod.service.AodTimerService
import com.pixel.timedaod.tile.AodQuickSettingsTileService
import com.pixel.timedaod.ui.AodPulseScreen
import com.pixel.timedaod.ui.AodUiSnapshot
import com.pixel.timedaod.ui.theme.AodPulseTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var onPermissionRefresh: (() -> Unit)? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        onPermissionRefresh?.invoke()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as AodPulseApplication
        val preferences = app.preferences
        val controller = app.aodController

        setContent {
            AodPulseTheme {
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current

                val config by preferences.config.collectAsState()
                val runtime by AodStatusBus.runtimeState.collectAsState()
                val eventLog by AodStatusBus.eventLog.collectAsState()
                val observedAod by controller.observeDozeAlwaysOn().collectAsState(
                    initial = controller.readDozeAlwaysOn()
                )

                var refreshTick by remember { mutableIntStateOf(0) }

                DisposableEffect(lifecycleOwner) {
                    onPermissionRefresh = { refreshTick++ }
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            refreshTick++
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        onPermissionRefresh = null
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                // Re-sync tile and service whenever permissions or config are inspected on resume.
                LaunchedEffect(refreshTick) {
                    AodTimerService.requestTileRefresh(this@MainActivity)
                    if (config.enabled && controller.hasWriteSecureSettingsPermission()) {
                        AodTimerService.start(this@MainActivity)
                    }
                }

                val hasWriteSecure = remember(refreshTick) {
                    controller.hasWriteSecureSettingsPermission()
                }
                val isIgnoringBatteryOpt = remember(refreshTick) {
                    controller.isIgnoringBatteryOptimizations()
                }
                val hasPostNotifications = remember(refreshTick) {
                    controller.hasPostNotificationsPermission()
                }
                val canScheduleExactAlarms = remember(refreshTick) {
                    controller.canScheduleExactAlarms()
                }
                val systemDozeEnabled = remember(refreshTick, observedAod) {
                    controller.readDozeEnabled()
                }

                val uiSnapshot = AodUiSnapshot(
                    config = config,
                    runtime = runtime,
                    eventLog = eventLog,
                    systemAodObserved = observedAod,
                    systemDozeEnabled = systemDozeEnabled,
                    hasWriteSecureSettings = hasWriteSecure,
                    isIgnoringBatteryOpt = isIgnoringBatteryOpt,
                    hasPostNotifications = hasPostNotifications,
                    canScheduleExactAlarms = canScheduleExactAlarms,
                    isPixelDevice = controller.isPixelDevice(),
                    deviceSummary = controller.deviceSummary(),
                    adbGrantCommand = controller.adbGrantCommand(),
                    wirelessShellCommand = controller.wirelessShellGrantCommand(),
                    canRequestAddTile = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                )

                AodPulseScreen(
                    ui = uiSnapshot,
                    snackbarHostState = snackbarHostState,
                    onToggleEnabled = { enable ->
                        if (enable && !controller.hasWriteSecureSettingsPermission()) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Grant WRITE_SECURE_SETTINGS via ADB first.")
                            }
                        } else {
                            preferences.update { it.copy(enabled = enable) }
                            if (enable) {
                                AodTimerService.start(this@MainActivity).onFailure { err ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Failed to start service: ${err.message}")
                                    }
                                }
                            } else {
                                AodTimerService.stop(this@MainActivity)
                            }
                            AodTimerService.requestTileRefresh(this@MainActivity)
                        }
                    },
                    onDurationChange = { seconds ->
                        preferences.update { it.copy(durationSeconds = seconds) }
                        if (preferences.current.enabled && controller.hasWriteSecureSettingsPermission()) {
                            AodTimerService.refreshConfig(this@MainActivity)
                        }
                        AodTimerService.requestTileRefresh(this@MainActivity)
                    },
                    onModeChange = { mode ->
                        preferences.update { it.copy(mode = mode) }
                        if (preferences.current.enabled && controller.hasWriteSecureSettingsPermission()) {
                            AodTimerService.refreshConfig(this@MainActivity)
                        }
                    },
                    onKeepOnChargingChange = { value ->
                        preferences.update { it.copy(keepOnWhileCharging = value) }
                        if (preferences.current.enabled && controller.hasWriteSecureSettingsPermission()) {
                            AodTimerService.refreshConfig(this@MainActivity)
                        }
                    },
                    onPauseBatterySaverChange = { value ->
                        preferences.update { it.copy(pauseInBatterySaver = value) }
                        if (preferences.current.enabled && controller.hasWriteSecureSettingsPermission()) {
                            AodTimerService.refreshConfig(this@MainActivity)
                        }
                    },
                    onPocketOffChange = { value ->
                        preferences.update { it.copy(turnOffInPocket = value) }
                    },
                    onStartOnBootChange = { value ->
                        preferences.update { it.copy(startOnBoot = value) }
                    },
                    onRestoreBehaviorChange = { behavior ->
                        preferences.update { it.copy(restoreBehavior = behavior) }
                    },
                    onCopyCommand = { label, command ->
                        copyToClipboard(label, command)
                        scope.launch {
                            snackbarHostState.showSnackbar("$label copied to clipboard")
                        }
                    },
                    onRequestBatteryOptExemption = {
                        openBatteryOptimizationSettings()
                    },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onOpenExactAlarmSettings = {
                        openExactAlarmSettings()
                    },
                    onOpenDisplaySettings = {
                        openDisplaySettings()
                    },
                    onRequestAddTile = {
                        requestAddQuickSettingsTile { message ->
                            scope.launch { snackbarHostState.showSnackbar(message) }
                        }
                    },
                    onTestTimer = {
                        AodTimerService.triggerTestLock(this@MainActivity)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "Running ${preferences.current.durationSeconds}s test timer on system AOD"
                            )
                        }
                    },
                    onClearLog = {
                        AodStatusBus.clearLog()
                    }
                )
            }
        }
    }

    private fun copyToClipboard(label: String, text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    @SuppressLint("BatteryLife")
    private fun openBatteryOptimizationSettings() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        runCatching { startActivity(intent) }
            .onFailure {
                runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:$packageName")
            }
            runCatching { startActivity(intent) }
        }
    }

    private fun openDisplaySettings() {
        runCatching { startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
    }

    private fun requestAddQuickSettingsTile(onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult("Add AOD Pulse from Quick Settings edit menu")
            return
        }
        val statusBarManager = getSystemService(StatusBarManager::class.java) ?: return
        statusBarManager.requestAddTileService(
            ComponentName(this, AodQuickSettingsTileService::class.java),
            getString(R.string.tile_label),
            Icon.createWithResource(this, R.drawable.ic_tile_aod),
            mainExecutor
        ) { result ->
            val msg = when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Added AOD Pulse tile to Quick Settings"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "AOD Pulse tile is already added"
                else -> "Tile not added"
            }
            onResult(msg)
        }
    }
}
