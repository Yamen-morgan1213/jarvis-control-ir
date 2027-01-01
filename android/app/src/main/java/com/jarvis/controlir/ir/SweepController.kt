package com.jarvis.controlir.ir

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class SweepPhase(val id: String) {
    IDLE("idle"),
    RUNNING("running"),
    PAUSED("paused"),
    VERIFYING("verifying"),
    LOCKED("locked"),
    STOPPED("stopped")
}

data class SweepState(
    val phase: SweepPhase = SweepPhase.IDLE,
    val category: IrCategory = IrCategory.TV,
    val isAllCategoriesMode: Boolean = false,
    val deepScanEnabled: Boolean = true,
    val suggestedRemoteName: String? = null,
    val suggestedRoom: String = "Living Room",
    val paceMs: Long = 1100L,
    val currentIndex: Int = 0,
    val totalCodesets: Int = 0,
    val currentCodeset: IrCodeset? = null,
    val pulseCounter: Int = 0,
    val lockedRemote: SavedRemote? = null,
    val triggeredByMcp: Boolean = false,
    val lastError: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val activeCategory: IrCategory
        get() = currentCodeset?.category ?: category

    fun toJson(): JSONObject = JSONObject().apply {
        put("state", phase.id)
        put("category", if (isAllCategoriesMode) "all" else category.id)
        put("deepScan", deepScanEnabled)
        if (!suggestedRemoteName.isNullOrBlank()) put("remoteName", suggestedRemoteName)
        put("room", suggestedRoom)
        put("paceMs", paceMs)
        put("currentIndex", currentIndex)
        put("totalCodesets", totalCodesets)
        currentCodeset?.let { cs ->
            put("currentCategory", cs.category.id)
            put("currentBrand", cs.brand)
            put("currentCodesetId", cs.id)
            put("currentVariant", cs.variantLabel)
            put("currentProtocol", cs.protocolLabel)
        }
        lockedRemote?.let { rem ->
            put("locked", true)
            put("lockedCategory", rem.category.id)
            put("lockedBrand", rem.brand)
            put("lockedCodesetId", rem.codesetId)
            put("lockedRemoteName", rem.name)
            put("lockedRoom", rem.room)
            put("availableButtons", JSONArray(rem.availableButtons()))
        }
        if (!lastError.isNullOrBlank()) put("error", lastError)
        put("updatedAt", updatedAt)
    }
}

/**
 * Ultimate Live Auto-Sweep Controller supporting:
 * 1) Category Auto-Sweep (Egypt/MENA brands + Deep Scan OEM boards)
 * 2) Mega "ALL IR DEVICES" Sweep (`category == null`) firing across EVERY category & protocol
 * 3) Live Pace adjustment (Fast 0.7s / Normal 1.1s / Slow 1.8s), Pause, Back 1 Step, Verify, 1-Tap Lock & Save!
 */
class SweepController(
    private val hardware: IrHardwareEngine,
    private val onStateBroadcast: (SweepState) -> Unit,
    private val onSaveLockedRemote: (SavedRemote) -> Unit,
    private val onHapticTick: () -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var sweepJob: Job? = null
    private var queue: List<IrCodeset> = emptyList()

    private val _state = MutableStateFlow(SweepState())
    val state: StateFlow<SweepState> = _state.asStateFlow()

    private fun publish(newState: SweepState) {
        val stamped = newState.copy(updatedAt = System.currentTimeMillis())
        _state.value = stamped
        onStateBroadcast(stamped)
    }

    fun start(
        category: IrCategory?, // null = MEGA ALL-DEVICE SWEEP across all categories!
        suggestedRemoteName: String? = null,
        suggestedRoom: String = "Living Room",
        paceMs: Long = 1100L,
        deepScan: Boolean = true,
        triggeredByMcp: Boolean = false
    ): Result<SweepState> {
        if (!hardware.hasIrEmitter()) {
            val err = "No built-in IR emitter detected on this device (hasIrEmitter == false)."
            publish(
                SweepState(
                    phase = SweepPhase.STOPPED,
                    category = category ?: IrCategory.TV,
                    isAllCategoriesMode = category == null,
                    lastError = err
                )
            )
            return Result.failure(IllegalStateException(err))
        }

        val codesets = if (category == null) {
            IrCatalog.megaSweepAllCodesets(includeDeepScan = deepScan)
        } else {
            IrCatalog.codesetsForCategory(category, includeDeepScan = deepScan)
        }
        if (codesets.isEmpty()) {
            return Result.failure(IllegalArgumentException("No sweepable codesets available."))
        }

        sweepJob?.cancel()
        queue = codesets
        val clampedPace = paceMs.coerceIn(500L, 4000L)

        val initial = SweepState(
            phase = SweepPhase.RUNNING,
            category = category ?: codesets[0].category,
            isAllCategoriesMode = category == null,
            deepScanEnabled = deepScan,
            suggestedRemoteName = suggestedRemoteName?.takeIf { it.isNotBlank() },
            suggestedRoom = suggestedRoom.ifBlank { "Living Room" },
            paceMs = clampedPace,
            currentIndex = 0,
            totalCodesets = codesets.size,
            currentCodeset = codesets[0],
            pulseCounter = 0,
            lockedRemote = null,
            triggeredByMcp = triggeredByMcp,
            lastError = null
        )
        publish(initial)
        launchSweepLoop(startIndex = 0)
        return Result.success(_state.value)
    }

    fun setPace(paceMs: Long) {
        publish(_state.value.copy(paceMs = paceMs.coerceIn(500L, 4000L)))
    }

    private fun launchSweepLoop(startIndex: Int) {
        sweepJob?.cancel()
        sweepJob = scope.launch {
            var idx = startIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
            while (isActive && _state.value.phase == SweepPhase.RUNNING && idx < queue.size) {
                val cs = queue[idx]
                publish(
                    _state.value.copy(
                        currentIndex = idx,
                        currentCodeset = cs,
                        pulseCounter = _state.value.pulseCounter + 1,
                        lastError = null
                    )
                )
                val sig = cs.encodeButton(cs.category.sweepTestButton)
                if (sig != null) {
                    val report = hardware.transmit(sig, repeat = 1)
                    if (report.ok) {
                        onHapticTick()
                    } else {
                        publish(_state.value.copy(phase = SweepPhase.PAUSED, lastError = report.error))
                        return@launch
                    }
                }
                delay(_state.value.paceMs)
                if (_state.value.phase != SweepPhase.RUNNING) return@launch
                idx++
                if (idx >= queue.size) {
                    publish(_state.value.copy(phase = SweepPhase.PAUSED))
                    return@launch
                }
            }
        }
    }

    fun pause() {
        if (_state.value.phase == SweepPhase.RUNNING) {
            sweepJob?.cancel()
            publish(_state.value.copy(phase = SweepPhase.PAUSED))
        }
    }

    fun resume() {
        val cur = _state.value
        if (cur.phase == SweepPhase.PAUSED || cur.phase == SweepPhase.VERIFYING) {
            val nextIdx = if (cur.currentIndex >= queue.size - 1) 0 else cur.currentIndex + 1
            publish(cur.copy(phase = SweepPhase.RUNNING, currentIndex = nextIdx, currentCodeset = queue.getOrNull(nextIdx)))
            launchSweepLoop(nextIdx)
        }
    }

    fun stepBackAndFire() {
        val cur = _state.value
        if (queue.isEmpty()) return
        sweepJob?.cancel()
        val prevIdx = (cur.currentIndex - 1).coerceAtLeast(0)
        val cs = queue[prevIdx]
        publish(
            cur.copy(
                phase = SweepPhase.PAUSED,
                currentIndex = prevIdx,
                currentCodeset = cs,
                pulseCounter = cur.pulseCounter + 1
            )
        )
        scope.launch {
            cs.encodeButton(cs.category.sweepTestButton)?.let { sig ->
                hardware.transmit(sig)
                onHapticTick()
            }
        }
    }

    fun markReacted() {
        sweepJob?.cancel()
        if (_state.value.currentCodeset == null) return
        publish(_state.value.copy(phase = SweepPhase.VERIFYING))
    }

    fun fireVerifyButton(button: String) {
        val cs = _state.value.currentCodeset ?: return
        scope.launch {
            cs.encodeButton(button)?.let { sig ->
                hardware.transmit(sig)
                onHapticTick()
            }
        }
    }

    fun rejectAndContinue() {
        val cur = _state.value
        if (queue.isEmpty()) return
        val nextIdx = (cur.currentIndex + 1).coerceAtMost(queue.size - 1)
        publish(cur.copy(phase = SweepPhase.RUNNING, currentIndex = nextIdx, currentCodeset = queue[nextIdx]))
        launchSweepLoop(nextIdx)
    }

    fun lockAndSave(customName: String?, customRoom: String?): SavedRemote? {
        sweepJob?.cancel()
        val cur = _state.value
        val cs = cur.currentCodeset ?: return null
        val finalRoom = customRoom?.trim()?.takeIf { it.isNotEmpty() } ?: cur.suggestedRoom
        val finalName = customName?.trim()?.takeIf { it.isNotEmpty() }
            ?: cur.suggestedRemoteName
            ?: "$finalRoom ${cs.brand} ${cs.category.shortName}"

        val saved = SavedRemote(
            id = "rem_${System.currentTimeMillis()}_${cs.id}",
            name = finalName,
            room = finalRoom,
            category = cs.category,
            brand = cs.brand,
            codesetId = cs.id
        )
        onSaveLockedRemote(saved)
        publish(
            cur.copy(
                phase = SweepPhase.LOCKED,
                lockedRemote = saved
            )
        )
        return saved
    }

    fun stop() {
        sweepJob?.cancel()
        val cur = _state.value
        if (cur.phase != SweepPhase.IDLE) {
            publish(cur.copy(phase = SweepPhase.STOPPED, triggeredByMcp = false))
        }
    }

    fun resetToIdle() {
        sweepJob?.cancel()
        publish(SweepState(phase = SweepPhase.IDLE))
    }
}
