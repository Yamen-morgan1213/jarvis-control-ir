package com.jarvis.controlir

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.jarvis.controlir.ir.AcState
import com.jarvis.controlir.ir.IrCatalog
import com.jarvis.controlir.ir.IrCategory
import com.jarvis.controlir.ir.IrSignal
import com.jarvis.controlir.ir.SavedRemote
import com.jarvis.controlir.service.IrKeepaliveService
import com.jarvis.controlir.ui.screens.BrandPickerScreen
import com.jarvis.controlir.ui.screens.CategoryPickerScreen
import com.jarvis.controlir.ui.screens.HomeScreen
import com.jarvis.controlir.ui.screens.RawIrLabScreen
import com.jarvis.controlir.ui.screens.RemoteScreen
import com.jarvis.controlir.ui.screens.SettingsScreen
import com.jarvis.controlir.ui.screens.SweepScreen
import com.jarvis.controlir.ui.theme.JarvisControlIrTheme
import kotlinx.coroutines.launch

private sealed interface ScreenRoute {
    data object Home : ScreenRoute
    data object PickCategory : ScreenRoute
    data class PickBrand(val category: IrCategory, val initialBrand: String? = null) : ScreenRoute
    data object Sweep : ScreenRoute
    data class Remote(val remoteId: String) : ScreenRoute
    data class RawLab(val initialRemoteName: String = "Custom IR Lab") : ScreenRoute
    data object Settings : ScreenRoute
}

class MainActivity : ComponentActivity() {

    private val openSweepTrigger = mutableStateOf(false)

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Foreground keepalive works regardless; permission enables visible status pill */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (intent?.getBooleanExtra(EXTRA_OPEN_SWEEP, false) == true) {
            openSweepTrigger.value = true
        }

        val app = JarvisIrApp.instance
        if (app.settings.snapshot.value.keepaliveEnabled && app.settings.snapshot.value.isConfigured) {
            IrKeepaliveService.start(this)
        }

        setContent {
            JarvisControlIrTheme {
                JarvisIrRoot(
                    app = app,
                    openSweepRequested = openSweepTrigger.value,
                    onConsumeOpenSweep = { openSweepTrigger.value = false },
                    onToast = { msg -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_SWEEP, false)) {
            openSweepTrigger.value = true
        }
    }

    companion object {
        const val EXTRA_OPEN_SWEEP = "open_sweep"
    }
}

@Composable
private fun JarvisIrRoot(
    app: JarvisIrApp,
    openSweepRequested: Boolean,
    onConsumeOpenSweep: () -> Unit,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var route by remember { mutableStateOf<ScreenRoute>(ScreenRoute.Home) }

    val remotes by app.repository.remotes.collectAsState()
    val settings by app.settings.snapshot.collectAsState()
    val connectionState by app.connectionState.collectAsState()
    val lastConnMsg by app.lastConnectionMessage.collectAsState()
    val sweepState by app.sweepController.state.collectAsState()
    val updateState by app.selfUpdater.state.collectAsState()
    val lastPulseAtMs by app.hardware.lastPulseAtMs.collectAsState()

    val hasIrEmitter = remember { app.hardware.hasIrEmitter() }
    val carrierRanges = remember { app.hardware.getCarrierFrequencyRanges() }

    // Silent update check on launch (checks both GitHub Releases & Worker /updates)
    LaunchedEffect(Unit) {
        app.selfUpdater.checkForUpdates(silent = true)
    }

    LaunchedEffect(openSweepRequested) {
        if (openSweepRequested) {
            route = ScreenRoute.Sweep
            onConsumeOpenSweep()
        }
    }

    BackHandler(enabled = route != ScreenRoute.Home) {
        route = when (val cur = route) {
            is ScreenRoute.PickBrand -> ScreenRoute.PickCategory
            is ScreenRoute.Sweep -> {
                app.sweepController.stop()
                ScreenRoute.Home
            }
            else -> ScreenRoute.Home
        }
    }

    fun fireRemoteButton(remote: SavedRemote, button: String) {
        scope.launch {
            val rawBtn = remote.customButtons.firstOrNull { it.name.equals(button, ignoreCase = true) }
            val sig: IrSignal? = if (rawBtn != null) {
                IrSignal(rawBtn.carrierHz, rawBtn.patternUs.toIntArray(), "CUSTOM_RAW")
            } else {
                IrCatalog.findCodesetById(remote.codesetId)?.encodeButton(button, remote.acState)
            }
            if (sig == null) {
                onToast("Button '$button' unavailable for ${remote.brand}")
                return@launch
            }
            val report = app.hardware.transmit(sig, repeat = settings.signalBoost)
            if (report.ok) {
                app.pulseHapticTick()
            } else {
                onToast(report.error ?: "No IR blaster available")
            }
        }
    }

    fun fireRemoteAcState(remote: SavedRemote, nextState: AcState) {
        scope.launch {
            val cs = IrCatalog.findCodesetById(remote.codesetId)
            val sig = cs?.encodeButton("STATE", nextState)
            if (sig == null) {
                onToast("Unable to encode HVAC state for ${remote.brand}")
                return@launch
            }
            val report = app.hardware.transmit(sig, repeat = settings.signalBoost)
            if (report.ok) {
                app.repository.updateAcState(remote.id, nextState)
                app.pulseHapticTick()
            } else {
                onToast(report.error ?: "No IR blaster available")
            }
        }
    }

    fun startSweep(cat: IrCategory?, brandFilter: String? = null) {
        val res = app.sweepController.start(
            category = cat,
            deepScan = true,
            triggeredByMcp = false,
            brandFilter = brandFilter
        )
        res.fold(
            onSuccess = { route = ScreenRoute.Sweep },
            onFailure = { onToast(it.message ?: "Unable to start IR sweep") }
        )
    }

    when (val cur = route) {
        ScreenRoute.Home -> HomeScreen(
            remotes = remotes,
            connectionState = connectionState,
            hasIrEmitter = hasIrEmitter,
            sweepState = sweepState,
            updateState = updateState,
            onOpenRemote = { route = ScreenRoute.Remote(it.id) },
            onQuickPower = { rem ->
                val cs = IrCatalog.findCodesetById(rem.codesetId)
                if (rem.category == IrCategory.AC && cs?.hvacProtocol != null) {
                    fireRemoteAcState(rem, rem.acState.copy(power = !rem.acState.power))
                } else {
                    fireRemoteButton(rem, rem.category.sweepTestButton)
                }
            },
            onAddDevice = { route = ScreenRoute.PickCategory },
            onSelectCategoryDirectly = { cat ->
                route = if (cat == IrCategory.RAW) ScreenRoute.RawLab() else ScreenRoute.PickBrand(cat)
            },
            onStartMegaSweepAll = { startSweep(null) },
            onOpenSettings = { route = ScreenRoute.Settings },
            onOpenActiveSweep = { route = ScreenRoute.Sweep },
            onDownloadUpdate = { info -> scope.launch { app.selfUpdater.downloadAndInstall(info) } },
            onInstallUpdate = { file -> app.selfUpdater.launchApkInstaller(file) }
        )

        ScreenRoute.PickCategory -> CategoryPickerScreen(
            onBack = { route = ScreenRoute.Home },
            onSelectCategory = { cat ->
                route = if (cat == IrCategory.RAW) {
                    ScreenRoute.RawLab()
                } else {
                    ScreenRoute.PickBrand(cat)
                }
            },
            onSelectBrandDirectly = { cat, brand ->
                route = ScreenRoute.PickBrand(cat, initialBrand = brand)
            },
            onStartMegaSweep = { startSweep(null) }
        )

        is ScreenRoute.PickBrand -> BrandPickerScreen(
            category = cur.category,
            initialBrand = cur.initialBrand,
            onBack = { route = ScreenRoute.PickCategory },
            onStartAutoSweep = { cat -> startSweep(cat) },
            onStartBrandSweep = { cat, brand -> startSweep(cat, brand) },
            onTestCodesetButton = { cs, btn ->
                scope.launch {
                    val sig = cs.encodeButton(btn) ?: return@launch
                    val report = app.hardware.transmit(sig, repeat = settings.signalBoost)
                    if (report.ok) app.pulseHapticTick()
                    else onToast(report.error ?: "IR transmit failed")
                }
            },
            onSaveRemote = { saved ->
                val persisted = app.repository.saveRemote(saved)
                app.pulseHapticTick(strong = true)
                route = ScreenRoute.Remote(persisted.id)
            }
        )

        ScreenRoute.Sweep -> SweepScreen(
            sweepState = sweepState,
            controller = app.sweepController,
            onBack = { route = ScreenRoute.Home },
            onLockedAndOpen = { saved ->
                app.pulseHapticTick(strong = true)
                route = ScreenRoute.Remote(saved.id)
            }
        )

        is ScreenRoute.Remote -> {
            val remote = remotes.firstOrNull { it.id == cur.remoteId }
            if (remote == null) {
                route = ScreenRoute.Home
            } else {
                RemoteScreen(
                    remote = remote,
                    lastPulseAtMs = lastPulseAtMs,
                    signalBoost = settings.signalBoost,
                    onCycleSignalBoost = {
                        val next = (settings.signalBoost % 3) + 1
                        app.settings.setSignalBoost(next)
                        app.pulseHapticTick()
                        val label = when (next) {
                            1 -> "IR Boost: 1x (Standard)"
                            2 -> "IR Boost: 2x (Strong)"
                            else -> "IR Boost: 3x (Max Range)"
                        }
                        onToast(label)
                    },
                    onBack = { route = ScreenRoute.Home },
                    onSendButton = { btn -> fireRemoteButton(remote, btn) },
                    onSendAcState = { st -> fireRemoteAcState(remote, st) },
                    onSwitchCodeset = { nextCs ->
                        app.repository.updateCodeset(remote.id, nextCs)
                        app.pulseHapticTick()
                        onToast("Switched to ${nextCs.variantLabel}")
                    },
                    onOpenRawLabForRemote = { route = ScreenRoute.RawLab(initialRemoteName = remote.name) },
                    onDeleteRemote = {
                        app.repository.deleteRemote(remote.id)
                        route = ScreenRoute.Home
                    }
                )
            }
        }

        is ScreenRoute.RawLab -> RawIrLabScreen(
            hasIrEmitter = hasIrEmitter,
            carrierRanges = carrierRanges,
            lastPulseAtMs = lastPulseAtMs,
            initialRemoteName = cur.initialRemoteName,
            onBack = { route = ScreenRoute.Home },
            onTransmitSignal = { sig ->
                val report = app.hardware.transmit(sig)
                if (report.ok) {
                    app.pulseHapticTick()
                    Result.success("Transmitted ${report.carrierHz} Hz (${report.pulses} pulses, ${report.durationMs} ms)")
                } else {
                    Result.failure(IllegalStateException(report.error ?: "IR transmit failed"))
                }
            },
            onSaveCustomButton = { name, room, btn ->
                app.repository.addOrUpdateCustomButton(name, room, btn)
                app.pulseHapticTick(strong = true)
            }
        )

        ScreenRoute.Settings -> SettingsScreen(
            settings = settings,
            connectionState = connectionState,
            lastConnectionMessage = lastConnMsg,
            hasIrEmitter = hasIrEmitter,
            carrierRanges = carrierRanges,
            updateState = updateState,
            onBack = { route = ScreenRoute.Home },
            onSaveConnection = { relay, tok, name ->
                app.settings.saveConnection(relay, tok)
                app.settings.saveDeviceName(name)
                if (app.settings.snapshot.value.keepaliveEnabled) {
                    IrKeepaliveService.reconnect(app)
                }
            },
            onToggleKeepalive = { enabled ->
                app.settings.setKeepaliveEnabled(enabled)
                if (enabled) IrKeepaliveService.start(app) else IrKeepaliveService.stop(app)
            },
            onReconnectNow = { IrKeepaliveService.reconnect(app) },
            onCheckUpdates = { scope.launch { app.selfUpdater.checkForUpdates(silent = false) } },
            onDownloadUpdate = { info -> scope.launch { app.selfUpdater.downloadAndInstall(info) } },
            onInstallUpdate = { file -> app.selfUpdater.launchApkInstaller(file) }
        )
    }
}
