package com.jarvis.controlir.ir

import android.content.Context
import android.hardware.ConsumerIrManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

data class IrCarrierRangeInfo(val minHz: Int, val maxHz: Int)

data class IrTransmitReport(
    val ok: Boolean,
    val carrierHz: Int = 0,
    val pulses: Int = 0,
    val durationMs: Int = 0,
    val protocol: String = "",
    val error: String? = null
)

/**
 * Hardware interface wrapping Android's native ConsumerIrManager for the Oppo Reno 16 5G
 * IR blaster. Exposes full carrier frequency capabilities, thread-safe serialized transmission,
 * batched sequence runner (including "BTN*N" and "WAIT:ms"), and a live pulse indicator flow.
 */
class IrHardwareEngine(context: Context) {

    private val irManager: ConsumerIrManager? =
        context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    private val txMutex = Mutex()

    private val _lastPulseAtMs = MutableStateFlow(0L)
    val lastPulseAtMs: StateFlow<Long> = _lastPulseAtMs.asStateFlow()

    fun hasIrEmitter(): Boolean {
        return try {
            irManager?.hasIrEmitter() == true
        } catch (_: Throwable) {
            false
        }
    }

    fun getCarrierFrequencyRanges(): List<IrCarrierRangeInfo> {
        val mgr = irManager ?: return emptyList()
        if (!hasIrEmitter()) return emptyList()
        return try {
            mgr.carrierFrequencies?.map { IrCarrierRangeInfo(it.minFrequency, it.maxFrequency) }
                ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun carrierRangesToJson(): JSONArray = JSONArray().apply {
        getCarrierFrequencyRanges().forEach { r ->
            put(JSONObject().apply {
                put("minHz", r.minHz)
                put("maxHz", r.maxHz)
            })
        }
    }

    /**
     * Adjusts carrier frequency only if the hardware explicitly reports supported ranges
     * and the requested carrier lies outside them.
     */
    private fun clampCarrierToHardware(requestedHz: Int): Int {
        val ranges = getCarrierFrequencyRanges()
        if (ranges.isEmpty()) return requestedHz
        if (ranges.any { requestedHz in it.minHz..it.maxHz }) return requestedHz
        var closest = requestedHz
        var minDist = Int.MAX_VALUE
        for (r in ranges) {
            val candidate = requestedHz.coerceIn(r.minHz, r.maxHz)
            val dist = kotlin.math.abs(candidate - requestedHz)
            if (dist < minDist) {
                minDist = dist
                closest = candidate
            }
        }
        return closest
    }

    /**
     * Transmits an encoded IR signal synchronously under a mutex so concurrent bursts
     * from UI and MCP never collide on the IR LED hardware.
     */
    suspend fun transmit(signal: IrSignal, repeat: Int = 1, interRepeatGapMs: Long = 65L): IrTransmitReport {
        val mgr = irManager
        if (mgr == null || !hasIrEmitter()) {
            return IrTransmitReport(
                ok = false,
                error = "No built-in IR blaster hardware detected on this device (ConsumerIrManager.hasIrEmitter() == false)."
            )
        }
        if (signal.patternUs.size < 2) {
            return IrTransmitReport(ok = false, error = "Invalid IR pattern: must have at least 2 alternating mark/space values.")
        }

        val count = repeat.coerceIn(1, 20)
        val carrier = clampCarrierToHardware(signal.carrierHz)

        return txMutex.withLock {
            try {
                for (i in 0 until count) {
                    mgr.transmit(carrier, signal.patternUs)
                    _lastPulseAtMs.value = System.currentTimeMillis()
                    if (i < count - 1) {
                        delay(interRepeatGapMs)
                    }
                }
                IrTransmitReport(
                    ok = true,
                    carrierHz = carrier,
                    pulses = signal.patternUs.size,
                    durationMs = signal.totalDurationMs * count,
                    protocol = signal.protocolName
                )
            } catch (t: Throwable) {
                IrTransmitReport(
                    ok = false,
                    error = "ConsumerIrManager.transmit failed: ${t.message ?: t.javaClass.simpleName}"
                )
            }
        }
    }

    /**
     * Runs a batched sequence such as ["POWER", "WAIT:500", "VOL_UP*3", "RIGHT*2", "OK"].
     */
    suspend fun transmitSequence(
        sequence: List<String>,
        encoder: (String) -> IrSignal?,
        interStepGapMs: Long = 110L
    ): Result<List<String>> {
        if (!hasIrEmitter()) {
            return Result.failure(
                IllegalStateException("No built-in IR blaster hardware detected on this device (hasIrEmitter == false).")
            )
        }
        val executed = mutableListOf<String>()
        for (rawToken in sequence.take(25)) {
            val token = rawToken.trim()
            if (token.isEmpty()) continue
            if (token.uppercase().startsWith("WAIT:")) {
                val waitMs = token.substringAfter(":").trim().toLongOrNull()?.coerceIn(20L, 5000L) ?: 300L
                delay(waitMs)
                executed.add("WAIT:${waitMs}ms")
                continue
            }
            val parts = token.split("*")
            val btn = parts[0].trim().uppercase()
            val times = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(1, 15) ?: 1
            val sig = encoder(btn)
                ?: return Result.failure(IllegalArgumentException("Button '$btn' is not supported by this codeset."))
            val report = transmit(sig, repeat = times, interRepeatGapMs = 75L)
            if (!report.ok) {
                return Result.failure(IllegalStateException(report.error ?: "IR transmit failed on '$btn'"))
            }
            executed.add(if (times > 1) "$btn*$times" else btn)
            delay(interStepGapMs)
        }
        return Result.success(executed)
    }
}
