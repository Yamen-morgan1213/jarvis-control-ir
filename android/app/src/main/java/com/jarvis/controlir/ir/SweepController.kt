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

data class SweepHistoryEntry(
    val index: Int,
    val codesetId: String,
    val brand: String,
    val category: IrCategory,
    val variantLabel: String,
    val protocolLabel: String,
    val firedAtMs: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("index", index)
        put("codesetId", codesetId)
        put("brand", brand)
        put("category", category.id)
        put("variant", variantLabel)
        put("protocol", protocolLabel)
        put("firedAtMs", firedAtMs)
    }
}

data class SweepState(
    val phase: SweepPhase = SweepPhase.IDLE,
    val category: IrCategory = IrCategory.TV,
    val isAllCategoriesMode: Boolean = false,
    val deepScanEnabled: Boolean = true,
    val suggestedRemoteName: String? = null,
    val suggestedRoom: String = "Living Room",
    val paceMs: Long = 1500L,
    val currentIndex: Int = 0,
    val totalCodesets: Int = 0,
    val currentCodeset: IrCodeset? = null,
    val recentHistory: List<SweepHistoryEntry> = emptyList(),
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
            put("verifyButtons", JSONArray(cs.category.verifyButtons))
        }
        put("recentHistory", JSONArray().apply {
            recentHistory.forEach { put(it.toJson()) }
        })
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
 * Video-Player-Style Auto-Sweep Controller supporting:
 * 1) Strictly isolated Category Auto-Sweep (e.g. Fan sweep NEVER fires TV codes!)
 * 2) Mega "ALL IR DEVICES" Sweep (`category == null`) across every IR category
 * 3) Full timeline scrubbing: seekToAndFire(index), stepByAndFire(-5/-1/+1/+5), replayCurrent(), pause(), resume()
 * 4) Recent Fired History strip (last 8 signals with timestamps) so you never restart from 0
 * 5) 1-Tap Instant Auto-Save (`lockAndSave`) syncing immediately to Gemini MCP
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

    private fun appendHistory(existing: List<SweepHistoryEntry>, index: Int, cs: IrCodeset): List<SweepHistoryEntry> {
        val entry = SweepHistoryEntry(
            index = index,
            codesetId = cs.id,
            brand = cs.brand,
            category = cs.category,
            variantLabel = cs.variantLabel,
            protocolLabel = cs.protocolLabel,
            firedAtMs = System.currentTimeMillis()
        )
        val filtered = existing.filterNot { it.index == index && it.codesetId == cs.id }
        return (listOf(entry) + filtered).take(8)
    }

    fun start(
        category: IrCategory?, // null = MEGA ALL-DEVICE SWEEP across all 15 categories!
        suggestedRemoteName: String? = null,
        suggestedRoom: String = "Living Room",
        paceMs: Long = 1500L,
        deepScan: Boolean = true,
        triggeredByMcp: Boolean = false,
        brandFilter: String? = null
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
            IrCatalog.sweepCodesetsForCategory(category, brandFilter = brandFilter, includeDeepScan = deepScan)
        }
        if (codesets.isEmpty()) {
            return Result.failure(IllegalArgumentException("No sweepable codesets available."))
        }

        sweepJob?.cancel()
        queue = codesets
        val clampedPace = paceMs.coerceIn(700L, 4500L)

        val initial = SweepState(
            phase = SweepPhase.RUNNING,
            category = category ?: codesets[0].category,
            isAllCategoriesMode = category == null,
            deepScanEnabled = deepScan,
            suggestedRemoteName = suggestedRemoteName?.takeIf { it.isNotBlank() }
                ?: brandFilter?.takeIf { it.isNotBlank() }?.let { "$it ${category?.shortName ?: ""}".trim() },
            suggestedRoom = suggestedRoom.ifBlank { "Living Room" },
            paceMs = clampedPace,
            currentIndex = 0,
            totalCodesets = codesets.size,
            currentCodeset = codesets[0],
            recentHistory = emptyList(),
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
        publish(_state.value.copy(paceMs = paceMs.coerceIn(700L, 4500L)))
    }

    private fun launchSweepLoop(startIndex: Int) {
        sweepJob?.cancel()
        sweepJob = scope.launch {
            var idx = startIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
            while (isActive && _state.value.phase == SweepPhase.RUNNING && idx < queue.size) {
                val cs = queue[idx]
                val curState = _state.value
                publish(
                    curState.copy(
                        currentIndex = idx,
                        currentCodeset = cs,
                        recentHistory = appendHistory(curState.recentHistory, idx, cs),
                        pulseCounter = curState.pulseCounter + 1,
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
        if (queue.isEmpty()) return
        if (cur.phase == SweepPhase.PAUSED || cur.phase == SweepPhase.VERIFYING) {
            val nextIdx = if (cur.currentIndex >= queue.size - 1) 0 else cur.currentIndex + 1
            publish(cur.copy(phase = SweepPhase.RUNNING, currentIndex = nextIdx, currentCodeset = queue.getOrNull(nextIdx)))
            launchSweepLoop(nextIdx)
        }
    }

    /**
     * Video-style seek: pauses auto-play, jumps directly to [index], and immediately fires its test pulse!
     */
    fun seekToAndFire(index: Int): SweepState {
        val cur = _state.value
        if (queue.isEmpty()) return cur
        sweepJob?.cancel()
        val target = index.coerceIn(0, queue.lastIndex)
        val cs = queue[target]
        val next = cur.copy(
            phase = SweepPhase.PAUSED,
            currentIndex = target,
            currentCodeset = cs,
            recentHistory = appendHistory(cur.recentHistory, target, cs),
            pulseCounter = cur.pulseCounter + 1,
            lastError = null
        )
        publish(next)
        scope.launch {
            cs.encodeButton(cs.category.sweepTestButton)?.let { sig ->
                hardware.transmit(sig)
                onHapticTick()
            }
        }
        return _state.value
    }

    /**
     * Video-style step backward/forward by [delta] steps (e.g. -5, -1, +1, +5), auto-pausing and firing immediately.
     */
    fun stepByAndFire(delta: Int): SweepState {
        val cur = _state.value
        if (queue.isEmpty()) return cur
        return seekToAndFire(cur.currentIndex + delta)
    }

    fun stepBackAndFire(): SweepState = stepByAndFire(-1)

    fun stepForwardAndFire(): SweepState = stepByAndFire(+1)

    /**
     * Re-fires the current candidate immediately (pausing auto-sweep if running) so you can confirm it!
     */
    fun replayCurrent(): SweepState {
        val cur = _state.value
        if (queue.isEmpty()) return cur
        return seekToAndFire(cur.currentIndex)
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

    suspend fun fireVerifyButtonSync(button: String): Result<IrTransmitReport> {
        val cs = _state.value.currentCodeset
            ?: return Result.failure(IllegalStateException("No active sweep candidate to verify."))
        val sig = cs.encodeButton(button)
            ?: return Result.failure(IllegalArgumentException("Button '$button' not supported by ${cs.brand}."))
        val report = hardware.transmit(sig)
        if (report.ok) {
            onHapticTick()
            return Result.success(report)
        }
        return Result.failure(IllegalStateException(report.error ?: "IR transmit failed"))
    }

    fun rejectAndContinue() {
        val cur = _state.value
        if (queue.isEmpty()) return
        val nextIdx = (cur.currentIndex + 1).coerceAtMost(queue.size - 1)
        publish(cur.copy(phase = SweepPhase.RUNNING, currentIndex = nextIdx, currentCodeset = queue[nextIdx]))
        launchSweepLoop(nextIdx)
    }

    /**
     * Immediately locks & auto-saves the current candidate remote (1-tap Auto-Save with zero form friction!)
     * and syncs live to Gemini MCP.
     */
    fun lockAndSave(customName: String? = null, customRoom: String? = null): SavedRemote? {
        sweepJob?.cancel()
        val cur = _state.value
        val cs = cur.currentCodeset ?: return null
        val finalRoom = customRoom?.trim()?.takeIf { it.isNotEmpty() } ?: cur.suggestedRoom
        val finalName = customName?.trim()?.takeIf { it.isNotEmpty() }
            ?: cur.suggestedRemoteName
            ?: "${cs.brand} ${cs.category.shortName}"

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
