package com.jarvis.controlir

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.jarvis.controlir.data.AppSettings
import com.jarvis.controlir.data.RemoteRepository
import com.jarvis.controlir.ir.IrAssetDatabase
import com.jarvis.controlir.ir.IrHardwareEngine
import com.jarvis.controlir.ir.SweepController
import com.jarvis.controlir.service.IrKeepaliveService
import com.jarvis.controlir.service.SweepOverlayManager
import com.jarvis.controlir.update.SelfUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class McpConnectionState(val label: String) {
    UNCONFIGURED("Not Linked"),
    CONNECTING("Connecting"),
    CONNECTED("MCP Online"),
    RECONNECTING("Reconnecting"),
    DISCONNECTED("Offline")
}

class JarvisIrApp : Application() {

    lateinit var settings: AppSettings
        private set
    lateinit var hardware: IrHardwareEngine
        private set
    lateinit var repository: RemoteRepository
        private set
    lateinit var sweepController: SweepController
        private set
    lateinit var sweepOverlay: SweepOverlayManager
        private set
    lateinit var selfUpdater: SelfUpdater
        private set

    private val _connectionState = MutableStateFlow(McpConnectionState.DISCONNECTED)
    val connectionState: StateFlow<McpConnectionState> = _connectionState.asStateFlow()

    private val _lastConnectionMessage = MutableStateFlow("Ready")
    val lastConnectionMessage: StateFlow<String> = _lastConnectionMessage.asStateFlow()

    @Volatile
    var onPushRemotesToRelay: (() -> Unit)? = null

    @Volatile
    var onPushSweepToRelay: (() -> Unit)? = null

    override fun onCreate() {
        super.onCreate()
        instance = this

        IrAssetDatabase.init(this)
        settings = AppSettings(this)
        hardware = IrHardwareEngine(this)
        repository = RemoteRepository(this) {
            onPushRemotesToRelay?.invoke()
        }
        sweepController = SweepController(
            hardware = hardware,
            onStateBroadcast = { state ->
                sweepOverlay.update(state)
                onPushSweepToRelay?.invoke()
            },
            onSaveLockedRemote = { saved ->
                repository.saveRemote(saved)
            },
            onHapticTick = { pulseHapticTick() }
        )
        sweepOverlay = SweepOverlayManager(this, sweepController)
        selfUpdater = SelfUpdater(this, settings)

        if (settings.snapshot.value.keepaliveEnabled && settings.snapshot.value.isConfigured) {
            IrKeepaliveService.start(this)
        }
    }

    fun updateConnectionStatus(state: McpConnectionState, message: String) {
        _connectionState.value = state
        _lastConnectionMessage.value = message
    }

    fun pulseHapticTick(strong: Boolean = false) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effect = if (strong) {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                } else {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                }
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(if (strong) 25L else 12L)
            }
        } catch (_: Throwable) {
            // ignore haptic errors on devices without vibrator
        }
    }

    companion object {
        @Volatile
        lateinit var instance: JarvisIrApp
            private set
    }
}
