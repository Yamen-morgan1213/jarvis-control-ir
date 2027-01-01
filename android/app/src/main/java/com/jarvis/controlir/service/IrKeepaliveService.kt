package com.jarvis.controlir.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.jarvis.controlir.BuildConfig
import com.jarvis.controlir.JarvisIrApp
import com.jarvis.controlir.MainActivity
import com.jarvis.controlir.McpConnectionState
import com.jarvis.controlir.R
import com.jarvis.controlir.ir.AcState
import com.jarvis.controlir.ir.CustomRawButton
import com.jarvis.controlir.ir.IrCatalog
import com.jarvis.controlir.ir.IrCategory
import com.jarvis.controlir.ir.IrProtocols
import com.jarvis.controlir.ir.SavedRemote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Bulletproof ColorOS 16 ForegroundService (`START_STICKY`) keeping an always-on
 * OkHttp WebSocket to the Cloudflare Worker Durable Object with 15s protocol ping/pong,
 * 18s app-level JSON heartbeat updating `lastSeenAt`, fast backoff reconnect,
 * network-change recovery, and immediate structured MCP command execution.
 */
class IrKeepaliveService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val okHttp = OkHttpClient.Builder()
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile
    private var activeSocket: WebSocket? = null

    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private val backoffAttempts = AtomicInteger(0)
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val app: JarvisIrApp
        get() = JarvisIrApp.instance

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels()
        startForegroundCompat("Starting Jarvis Control IR...")

        app.onPushRemotesToRelay = { sendRemotesSync() }
        app.onPushSweepToRelay = { sendSweepUpdate() }
        registerNetworkWatcher()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                disconnectAndStop()
                return START_NOT_STICKY
            }
            ACTION_RECONNECT -> {
                backoffAttempts.set(0)
                connectNow()
                return START_STICKY
            }
            else -> {
                if (activeSocket == null) {
                    connectNow()
                }
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        app.onPushRemotesToRelay = null
        app.onPushSweepToRelay = null
        unregisterNetworkWatcher()
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        try {
            activeSocket?.close(1000, "Service destroyed")
        } catch (_: Throwable) {
        }
        activeSocket = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun disconnectAndStop() {
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        try {
            activeSocket?.close(1000, "Stopped by user")
        } catch (_: Throwable) {
        }
        activeSocket = null
        app.updateConnectionStatus(McpConnectionState.DISCONNECTED, "Keepalive paused")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun connectNow() {
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        try {
            activeSocket?.cancel()
        } catch (_: Throwable) {
        }
        activeSocket = null

        val snap = app.settings.snapshot.value
        if (!snap.isConfigured) {
            app.updateConnectionStatus(McpConnectionState.UNCONFIGURED, "Paste Secret Token in Settings")
            updateNotification("Not linked · Open Settings to paste Secret Token")
            return
        }

        app.updateConnectionStatus(McpConnectionState.CONNECTING, "Connecting to MCP relay...")
        updateNotification("Connecting to Cloudflare MCP relay...")

        val req = Request.Builder()
            .url(snap.wsUrl)
            .header("X-Device-Id", snap.deviceId)
            .header("X-Device-Name", snap.deviceName)
            .header("X-Device-Model", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
            .header("X-Android-Version", Build.VERSION.RELEASE ?: "16")
            .header("X-App-Version", BuildConfig.VERSION_NAME)
            .header("X-Has-Ir-Emitter", app.hardware.hasIrEmitter().toString())
            .build()

        activeSocket = okHttp.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket !== activeSocket) return
                backoffAttempts.set(0)
                app.updateConnectionStatus(McpConnectionState.CONNECTED, "Connected · Ready for Gemini")
                val irLabel = if (app.hardware.hasIrEmitter()) "IR Blaster Ready" else "No IR Hardware"
                updateNotification("MCP Online · $irLabel · ${app.repository.remotes.value.size} remotes")
                sendHello(webSocket)
                startAppHeartbeat(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket !== activeSocket) return
                serviceScope.launch {
                    handleInboundText(webSocket, text)
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== activeSocket) return
                activeSocket = null
                heartbeatJob?.cancel()
                if (code == 4000) {
                    // Replaced by newer socket
                    return
                }
                scheduleReconnect("Closed ($code)")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== activeSocket) return
                activeSocket = null
                heartbeatJob?.cancel()
                val reason = response?.code?.let { "HTTP $it" } ?: (t.message ?: "Network error")
                scheduleReconnect(reason)
            }
        })
    }

    private fun startAppHeartbeat(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = serviceScope.launch {
            while (isActive && activeSocket === ws) {
                delay(18_000L)
                if (activeSocket !== ws) break
                val frame = JSONObject().apply {
                    put("type", "ping")
                    put("ts", System.currentTimeMillis())
                }
                val sent = try {
                    ws.send(frame.toString())
                } catch (_: Throwable) {
                    false
                }
                if (!sent) {
                    scheduleReconnect("Heartbeat send failed")
                    break
                }
            }
        }
    }

    private fun scheduleReconnect(reason: String) {
        if (!app.settings.snapshot.value.keepaliveEnabled || !app.settings.snapshot.value.isConfigured) {
            app.updateConnectionStatus(McpConnectionState.DISCONNECTED, reason)
            updateNotification("Disconnected · $reason")
            return
        }
        val attempt = backoffAttempts.incrementAndGet()
        val delayMs = when (attempt) {
            1 -> 1_000L
            2 -> 2_000L
            3 -> 4_000L
            4 -> 8_000L
            else -> 15_000L
        }
        app.updateConnectionStatus(
            McpConnectionState.RECONNECTING,
            "Reconnecting in ${delayMs / 1000}s ($reason)"
        )
        updateNotification("Reconnecting ($reason)...")
        reconnectJob?.cancel()
        reconnectJob = serviceScope.launch {
            delay(delayMs)
            connectNow()
        }
    }

    private fun sendHello(ws: WebSocket) {
        val snap = app.settings.snapshot.value
        val frame = JSONObject().apply {
            put("type", "hello")
            put("deviceId", snap.deviceId)
            put("deviceName", snap.deviceName)
            put("model", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
            put("androidVersion", Build.VERSION.RELEASE ?: "16")
            put("appVersion", BuildConfig.VERSION_NAME)
            put("hasIrEmitter", app.hardware.hasIrEmitter())
            put("carrierRanges", app.hardware.carrierRangesToJson())
            put("remotes", app.repository.toSummaryJsonArray())
            put("sweepState", app.sweepController.state.value.toJson())
        }
        try {
            ws.send(frame.toString())
        } catch (_: Throwable) {
        }
    }

    private fun sendRemotesSync() {
        val ws = activeSocket ?: return
        val frame = JSONObject().apply {
            put("type", "remotes_sync")
            put("remotes", app.repository.toSummaryJsonArray())
        }
        try {
            ws.send(frame.toString())
            val irLabel = if (app.hardware.hasIrEmitter()) "IR Blaster Ready" else "No IR Hardware"
            updateNotification("MCP Online · $irLabel · ${app.repository.remotes.value.size} remotes")
        } catch (_: Throwable) {
        }
    }

    private fun sendSweepUpdate() {
        val ws = activeSocket ?: return
        val frame = JSONObject().apply {
            put("type", "sweep_update")
            put("sweepState", app.sweepController.state.value.toJson())
            put("remotes", app.repository.toSummaryJsonArray())
        }
        try {
            ws.send(frame.toString())
        } catch (_: Throwable) {
        }
    }

    private suspend fun handleInboundText(ws: WebSocket, raw: String) {
        val obj = try {
            JSONObject(raw)
        } catch (_: Throwable) {
            return
        }
        val type = obj.optString("type")
        if (type != "cmd") return

        val reqId = obj.optString("reqId")
        val action = obj.optString("action")
        val payload = obj.optJSONObject("payload") ?: JSONObject()

        val (ok, data, error) = try {
            executeCommand(action, payload)
        } catch (t: Throwable) {
            Triple(false, null, "Command '$action' failed: ${t.message ?: t.javaClass.simpleName}")
        }

        val reply = JSONObject().apply {
            put("type", "response")
            put("reqId", reqId)
            put("ok", ok)
            if (data != null) put("data", data)
            if (error != null) put("error", error)
            put("remotes", app.repository.toSummaryJsonArray())
            put("sweepState", app.sweepController.state.value.toJson())
        }
        try {
            ws.send(reply.toString())
        } catch (_: Throwable) {
        }
    }

    private suspend fun executeCommand(
        action: String,
        payload: JSONObject
    ): Triple<Boolean, JSONObject?, String?> {
        return when (action) {
            "list_devices" -> {
                val data = JSONObject().apply {
                    put("hasIrEmitter", app.hardware.hasIrEmitter())
                    put("carrierRanges", app.hardware.carrierRangesToJson())
                    put("remotes", app.repository.toSummaryJsonArray())
                    put("sweepState", app.sweepController.state.value.toJson())
                }
                Triple(true, data, null)
            }

            "list_catalog" -> {
                val cat = payload.optString("category").takeIf { it.isNotBlank() && it != "null" }
                val q = payload.optString("query").takeIf { it.isNotBlank() && it != "null" }
                Triple(true, IrCatalog.buildCatalogJson(cat, q), null)
            }

            "send_remote" -> executeSendRemote(payload)
            "send_brand" -> executeSendBrand(payload)
            "sweep_start" -> executeSweepStart(payload)
            "sweep_status" -> Triple(true, app.sweepController.state.value.toJson(), null)
            "sweep_control" -> executeSweepControl(payload)
            "sweep_stop" -> {
                app.sweepController.stop()
                Triple(true, JSONObject().apply {
                    put("stopped", true)
                    put("sweepState", app.sweepController.state.value.toJson())
                }, null)
            }
            "send_raw" -> executeSendRaw(payload)
            else -> Triple(false, null, "Unknown IR command action: $action")
        }
    }

    private suspend fun executeSendRemote(payload: JSONObject): Triple<Boolean, JSONObject?, String?> {
        if (!app.hardware.hasIrEmitter()) {
            return Triple(
                false,
                null,
                "No built-in IR blaster hardware detected on this phone (ConsumerIrManager.hasIrEmitter() == false)."
            )
        }
        val remoteName = payload.optString("remote_name").trim()
        var remote = app.repository.findByName(remoteName)
            ?: return Triple(
                false,
                null,
                "Saved remote '$remoteName' not found. Saved remotes: ${
                    app.repository.remotes.value.joinToString(", ") { "'${it.name}'" }.ifEmpty { "none" }
                }."
            )

        // Optional live variant switching if the user tells Gemini "try the next code"
        val switchVariant = payload.optString("switch_variant").takeIf { it.isNotBlank() && it != "null" }?.lowercase()
        val explicitCodesetId = payload.optString("codeset_id").takeIf { it.isNotBlank() && it != "null" }
        val variants = IrCatalog.variantsForSavedRemote(remote)
        if (explicitCodesetId != null) {
            val targetCs = IrCatalog.findCodesetById(explicitCodesetId)
            if (targetCs != null) {
                remote = app.repository.updateCodeset(remote.id, targetCs) ?: remote
            }
        } else if (switchVariant != null && variants.size > 1) {
            val curIdx = variants.indexOfFirst { it.id.equals(remote.codesetId, ignoreCase = true) }.coerceAtLeast(0)
            val nextIdx = when (switchVariant) {
                "prev", "previous", "back" -> if (curIdx <= 0) variants.lastIndex else curIdx - 1
                else -> (curIdx + 1) % variants.size
            }
            remote = app.repository.updateCodeset(remote.id, variants[nextIdx]) ?: remote
        }

        val button = payload.optString("button").takeIf { it.isNotBlank() && it != "null" }
        val repeat = payload.optInt("repeat", 1).coerceIn(1, 20)
        val seqArr = payload.optJSONArray("sequence")
        val acJson = payload.optJSONObject("ac_state")

        val codeset = IrCatalog.findCodesetById(remote.codesetId)
        val updatedVariants = IrCatalog.variantsForSavedRemote(remote)
        val activeVariantIdx = updatedVariants.indexOfFirst { it.id.equals(remote.codesetId, ignoreCase = true) }.coerceAtLeast(0)

        fun attachVariantMeta(obj: JSONObject) {
            obj.put("codesetId", remote.codesetId)
            if (codeset != null) obj.put("variantLabel", codeset.variantLabel)
            if (updatedVariants.isNotEmpty()) {
                obj.put("variantIndex", activeVariantIdx)
                obj.put("totalVariants", updatedVariants.size)
            }
        }

        // Stateful AC command
        if (acJson != null) {
            if (codeset?.hvacProtocol == null) {
                return Triple(false, null, "Remote '${remote.name}' is not a stateful HVAC AC remote.")
            }
            val nextAc = AcState.fromJson(acJson, remote.acState)
            val sig = codeset.encodeButton("STATE", nextAc)
                ?: return Triple(false, null, "Failed to encode HVAC state for ${codeset.brand}.")
            val report = app.hardware.transmit(sig, repeat = 1)
            if (!report.ok) return Triple(false, null, report.error)
            app.repository.updateAcState(remote.id, nextAc)
            app.pulseHapticTick()
            return Triple(true, JSONObject().apply {
                put("sent", true)
                put("remote", remote.name)
                put("brand", remote.brand)
                put("protocol", report.protocol)
                put("carrierHz", report.carrierHz)
                put("ac_state", nextAc.toJson())
                attachVariantMeta(this)
            }, null)
        }

        // Helper to resolve any button (catalog codeset OR custom raw button on this remote)
        fun resolveButtonSignal(btnName: String): com.jarvis.controlir.ir.IrSignal? {
            remote.customButtons.firstOrNull { it.name.equals(btnName, ignoreCase = true) }?.let { raw ->
                return com.jarvis.controlir.ir.IrSignal(raw.carrierHz, raw.patternUs.toIntArray(), "CUSTOM_RAW")
            }
            return codeset?.encodeButton(btnName, remote.acState)
        }

        // Batched sequence
        if (seqArr != null && seqArr.length() > 0) {
            val tokens = buildList {
                for (i in 0 until seqArr.length()) {
                    seqArr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
            val res = app.hardware.transmitSequence(tokens, ::resolveButtonSignal)
            return res.fold(
                onSuccess = { executed ->
                    app.pulseHapticTick()
                    Triple(true, JSONObject().apply {
                        put("sent", true)
                        put("remote", remote.name)
                        put("brand", remote.brand)
                        put("sequence_executed", JSONArray(executed))
                        attachVariantMeta(this)
                    }, null)
                },
                onFailure = { err -> Triple(false, null, err.message ?: "Sequence failed") }
            )
        }

        // Single button (with optional repeat)
        val btn = button ?: return Triple(false, null, "Provide 'button', 'sequence', or 'ac_state'.")
        val sig = resolveButtonSignal(btn)
            ?: return Triple(
                false,
                null,
                "Button '$btn' is not available on '${remote.name}'. Available: ${remote.availableButtons().take(30).joinToString(", ")}"
            )
        val report = app.hardware.transmit(sig, repeat = repeat)
        if (!report.ok) return Triple(false, null, report.error)
        app.pulseHapticTick()
        return Triple(true, JSONObject().apply {
            put("sent", true)
            put("remote", remote.name)
            put("brand", remote.brand)
            put("button", btn.uppercase())
            put("repeat", repeat)
            put("protocol", report.protocol)
            put("carrierHz", report.carrierHz)
            put("durationMs", report.durationMs)
            attachVariantMeta(this)
        }, null)
    }

    private suspend fun executeSendBrand(payload: JSONObject): Triple<Boolean, JSONObject?, String?> {
        if (!app.hardware.hasIrEmitter()) {
            return Triple(
                false,
                null,
                "No built-in IR blaster hardware detected on this phone (ConsumerIrManager.hasIrEmitter() == false)."
            )
        }
        val categoryId = payload.optString("category").trim()
        val brandQuery = payload.optString("brand").trim()
        val requestedCat = if (categoryId.equals("all", ignoreCase = true) || categoryId.isEmpty()) {
            null
        } else {
            IrCategory.fromId(categoryId)
                ?: return Triple(false, null, "Unknown IR category '$categoryId'.")
        }

        val variants = if (requestedCat != null) {
            IrCatalog.findCodesets(requestedCat, brandQuery)
        } else {
            IrCatalog.findCodesetsAcrossAllCategories(brandQuery)
        }
        if (variants.isEmpty()) {
            val available = if (requestedCat != null) {
                IrCatalog.brandsForCategory(requestedCat).take(30).joinToString(", ") + " (and ${IrCatalog.brandsForCategory(requestedCat).size} total)"
            } else {
                "Use ir_sweep_start(category='all') or ir_send_raw(protocol=...)"
            }
            return Triple(
                false,
                null,
                "No codeset found for brand '$brandQuery' in category '${requestedCat?.id ?: "all"}'. Top available: $available."
            )
        }

        val idx = payload.optInt("codeset_index", 0).coerceIn(0, variants.lastIndex)
        val codeset = variants[idx]
        val category = codeset.category
        val button = payload.optString("button").takeIf { it.isNotBlank() && it != "null" }
        val repeat = payload.optInt("repeat", 1).coerceIn(1, 20)
        val seqArr = payload.optJSONArray("sequence")
        val acJson = payload.optJSONObject("ac_state")
        val saveAs = payload.optString("save_as").takeIf { it.isNotBlank() && it != "null" }
        val autoSave = payload.optBoolean("auto_save", false)
        val room = payload.optString("room").takeIf { it.isNotBlank() && it != "null" } ?: "Living Room"

        var savedRemote: SavedRemote? = null
        fun maybeSave(acState: AcState = AcState()) {
            val targetName = saveAs ?: if (autoSave) "${codeset.brand} ${category.shortName}" else null
            if (targetName != null) {
                savedRemote = app.repository.saveRemote(
                    SavedRemote(
                        id = "rem_${System.currentTimeMillis()}_${codeset.id}",
                        name = targetName,
                        room = room,
                        category = category,
                        brand = codeset.brand,
                        codesetId = codeset.id,
                        acState = acState
                    )
                )
            }
        }

        if (acJson != null && codeset.hvacProtocol != null) {
            val acState = AcState.fromJson(acJson)
            val sig = codeset.encodeButton("STATE", acState)
                ?: return Triple(false, null, "Failed to encode HVAC state.")
            val report = app.hardware.transmit(sig)
            if (!report.ok) return Triple(false, null, report.error)
            maybeSave(acState)
            app.pulseHapticTick()
            return Triple(true, JSONObject().apply {
                put("sent", true)
                put("category", category.id)
                put("brand", codeset.brand)
                put("codesetId", codeset.id)
                put("variantLabel", codeset.variantLabel)
                put("codesetIndex", idx)
                put("totalBrandCodesets", variants.size)
                put("protocol", report.protocol)
                put("ac_state", acState.toJson())
                savedRemote?.let { put("saved_remote", it.name) }
            }, null)
        }

        if (seqArr != null && seqArr.length() > 0) {
            val tokens = buildList {
                for (i in 0 until seqArr.length()) {
                    seqArr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
            val res = app.hardware.transmitSequence(
                sequence = tokens,
                encoder = { b -> codeset.encodeButton(b) }
            )
            return res.fold(
                onSuccess = { executed ->
                    maybeSave()
                    app.pulseHapticTick()
                    Triple(true, JSONObject().apply {
                        put("sent", true)
                        put("category", category.id)
                        put("brand", codeset.brand)
                        put("codesetId", codeset.id)
                        put("variantLabel", codeset.variantLabel)
                        put("codesetIndex", idx)
                        put("totalBrandCodesets", variants.size)
                        put("sequence_executed", JSONArray(executed))
                        savedRemote?.let { put("saved_remote", it.name) }
                    }, null)
                },
                onFailure = { err -> Triple(false, null, err.message ?: "Sequence failed") }
            )
        }

        val btn = button ?: return Triple(false, null, "Provide 'button', 'sequence', or 'ac_state'.")
        val sig = codeset.encodeButton(btn)
            ?: return Triple(
                false,
                null,
                "Button '$btn' not found on ${codeset.brand} (${codeset.id}). Available: ${codeset.availableButtons().take(30).joinToString(", ")}"
            )
        val report = app.hardware.transmit(sig, repeat = repeat)
        if (!report.ok) return Triple(false, null, report.error)
        maybeSave()
        app.pulseHapticTick()
        return Triple(true, JSONObject().apply {
            put("sent", true)
            put("category", category.id)
            put("brand", codeset.brand)
            put("codesetId", codeset.id)
            put("variantLabel", codeset.variantLabel)
            put("codesetIndex", idx)
            put("totalBrandCodesets", variants.size)
            put("button", btn.uppercase())
            put("repeat", repeat)
            put("protocol", report.protocol)
            put("carrierHz", report.carrierHz)
            savedRemote?.let { put("saved_remote", it.name) }
        }, null)
    }

    private fun executeSweepStart(payload: JSONObject): Triple<Boolean, JSONObject?, String?> {
        val catId = payload.optString("category", "all").trim()
        val isAll = catId.isEmpty() || catId.equals("all", ignoreCase = true) || catId.equals("any", ignoreCase = true)
        val cat = if (isAll) null else {
            IrCategory.fromId(catId)
                ?: return Triple(false, null, "Invalid sweep category '$catId'. Use 'all', tv, ac, fan, camera, cctv, receiver, media, dvd, projector, audio, led, purifier, vacuum, heater, or appliance.")
        }
        val brandFilter = payload.optString("brand").takeIf { it.isNotBlank() && it != "null" }
        val remoteName = payload.optString("remote_name").takeIf { it.isNotBlank() && it != "null" }
        val room = payload.optString("room").takeIf { it.isNotBlank() && it != "null" } ?: "Living Room"
        val paceMs = payload.optLong("pace_ms", 1500L).coerceIn(700L, 4500L)
        val deepScan = payload.optBoolean("deep_scan", true)

        val started = app.sweepController.start(
            category = cat,
            suggestedRemoteName = remoteName,
            suggestedRoom = room,
            paceMs = paceMs,
            deepScan = deepScan,
            triggeredByMcp = true,
            brandFilter = brandFilter
        )

        return started.fold(
            onSuccess = { sweepState ->
                val label = if (brandFilter != null && cat != null) {
                    "$brandFilter ${cat.shortName}"
                } else {
                    cat?.displayName ?: "ALL IR Devices"
                }
                postSweepNotification(label)
                if (!app.sweepOverlay.canShowOverlay()) {
                    try {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            putExtra(MainActivity.EXTRA_OPEN_SWEEP, true)
                        }
                        startActivity(openIntent)
                    } catch (_: Throwable) {
                    }
                }
                Triple(true, JSONObject().apply {
                    put("started", true)
                    put("overlayActive", app.sweepOverlay.canShowOverlay())
                    put("instructions", "Point Oppo Reno 16 at the $label. Exhaustive hardware sweep started (${sweepState.totalCodesets} unique codes) with video-style scrub/Prev/Next controls and 1-tap Auto-Save. If the user says it reacted a moment ago, call ir_sweep_control(action='prev') or check recentHistory in ir_sweep_status, verify with action='verify', and save immediately with action='lock_and_save'.")
                    put("sweepState", sweepState.toJson())
                }, null)
            },
            onFailure = { err -> Triple(false, null, err.message ?: "Failed to start IR sweep") }
        )
    }

    private suspend fun executeSweepControl(payload: JSONObject): Triple<Boolean, JSONObject?, String?> {
        val action = payload.optString("action").trim().lowercase()
        val steps = payload.optInt("steps", 1).coerceIn(1, 15)
        return when (action) {
            "pause" -> {
                app.sweepController.pause()
                Triple(true, JSONObject().apply {
                    put("action", "pause")
                    put("sweepState", app.sweepController.state.value.toJson())
                }, null)
            }
            "resume", "play" -> {
                app.sweepController.resume()
                Triple(true, JSONObject().apply {
                    put("action", "resume")
                    put("sweepState", app.sweepController.state.value.toJson())
                }, null)
            }
            "prev", "back", "rewind" -> {
                val st = app.sweepController.stepByAndFire(-steps)
                Triple(true, JSONObject().apply {
                    put("action", "prev")
                    put("steps", steps)
                    put("sweepState", st.toJson())
                }, null)
            }
            "next", "forward" -> {
                val st = app.sweepController.stepByAndFire(+steps)
                Triple(true, JSONObject().apply {
                    put("action", "next")
                    put("steps", steps)
                    put("sweepState", st.toJson())
                }, null)
            }
            "jump", "seek" -> {
                val idx = payload.optInt("index", 0)
                val st = app.sweepController.seekToAndFire(idx)
                Triple(true, JSONObject().apply {
                    put("action", "jump")
                    put("index", st.currentIndex)
                    put("sweepState", st.toJson())
                }, null)
            }
            "replay", "retry" -> {
                val st = app.sweepController.replayCurrent()
                Triple(true, JSONObject().apply {
                    put("action", "replay")
                    put("sweepState", st.toJson())
                }, null)
            }
            "verify" -> {
                val st = app.sweepController.state.value
                val btn = payload.optString("button").takeIf { it.isNotBlank() && it != "null" }
                    ?: st.activeCategory.verifyButtons.firstOrNull()
                    ?: "POWER"
                app.sweepController.pause()
                val res = app.sweepController.fireVerifyButtonSync(btn)
                res.fold(
                    onSuccess = { rep ->
                        Triple(true, JSONObject().apply {
                            put("action", "verify")
                            put("button", btn.uppercase())
                            put("protocol", rep.protocol)
                            put("carrierHz", rep.carrierHz)
                            put("sweepState", app.sweepController.state.value.toJson())
                        }, null)
                    },
                    onFailure = { err -> Triple(false, null, err.message ?: "Verify transmit failed") }
                )
            }
            "lock_and_save", "save", "lock" -> {
                val customName = payload.optString("remote_name").takeIf { it.isNotBlank() && it != "null" }
                val customRoom = payload.optString("room").takeIf { it.isNotBlank() && it != "null" }
                val saved = app.sweepController.lockAndSave(customName, customRoom)
                    ?: return Triple(false, null, "No active sweep candidate to save. Start a sweep first with ir_sweep_start.")
                app.pulseHapticTick(strong = true)
                Triple(true, JSONObject().apply {
                    put("action", "lock_and_save")
                    put("saved", true)
                    put("remote_name", saved.name)
                    put("room", saved.room)
                    put("category", saved.category.id)
                    put("brand", saved.brand)
                    put("codesetId", saved.codesetId)
                    put("availableButtons", JSONArray(saved.availableButtons()))
                    put("sweepState", app.sweepController.state.value.toJson())
                }, null)
            }
            else -> Triple(
                false,
                null,
                "Invalid sweep_control action '$action'. Use: pause, resume, prev, next, jump, replay, verify, lock_and_save."
            )
        }
    }

    private suspend fun executeSendRaw(payload: JSONObject): Triple<Boolean, JSONObject?, String?> {
        if (!app.hardware.hasIrEmitter()) {
            return Triple(
                false,
                null,
                "No built-in IR blaster hardware detected on this phone (ConsumerIrManager.hasIrEmitter() == false)."
            )
        }
        val pronto = payload.optString("pronto_hex").takeIf { it.isNotBlank() && it != "null" }
        val protocol = payload.optString("protocol").takeIf { it.isNotBlank() && it != "null" }
        val repeat = payload.optInt("repeat", 1).coerceIn(1, 10)
        val saveAs = payload.optString("save_as").takeIf { it.isNotBlank() && it != "null" }
        val buttonName = payload.optString("button_name").takeIf { it.isNotBlank() && it != "null" } ?: "CUSTOM"
        val room = payload.optString("room").takeIf { it.isNotBlank() && it != "null" } ?: "Living Room"

        val signal = when {
            pronto != null -> IrProtocols.decodeProntoHex(pronto).getOrElse {
                return Triple(false, null, it.message ?: "Invalid Pronto Hex string.")
            }
            protocol != null -> {
                val hexStr = payload.optString("hex").takeIf { it.isNotBlank() && it != "null" }
                val hexLong = hexStr?.removePrefix("0x")?.removePrefix("0X")?.toLongOrNull(16)
                val addr = payload.optInt("address", 0)
                val subAddr = payload.optInt("sub_address", 0)
                val cmd = payload.optInt("command", 0)
                IrProtocols.synthesize(protocol, addr, subAddr, cmd, hexLong).getOrElse {
                    return Triple(false, null, it.message ?: "Protocol synthesis failed.")
                }
            }
            else -> {
                val hz = payload.optInt("carrier_hz", 38000)
                val arr = payload.optJSONArray("pattern_us")
                    ?: return Triple(false, null, "Provide 'pronto_hex', 'protocol' (e.g. nec/samsung32/sony20/rc5/rc6/canon/nikon), OR 'carrier_hz' + 'pattern_us'.")
                val pat = IntArray(arr.length()) { arr.optInt(it) }
                com.jarvis.controlir.ir.IrSignal(hz, pat, "RAW")
            }
        }

        val report = app.hardware.transmit(signal, repeat = repeat)
        if (!report.ok) return Triple(false, null, report.error)
        app.pulseHapticTick()

        var savedName: String? = null
        if (saveAs != null) {
            val saved = app.repository.addOrUpdateCustomButton(
                remoteName = saveAs,
                room = room,
                button = CustomRawButton(
                    name = buttonName,
                    carrierHz = signal.carrierHz,
                    patternUs = signal.patternUs.toList(),
                    prontoHex = pronto
                )
            )
            savedName = saved.name
        }

        return Triple(true, JSONObject().apply {
            put("sent", true)
            put("carrierHz", report.carrierHz)
            put("pulses", report.pulses)
            put("durationMs", report.durationMs)
            put("protocol", report.protocol)
            if (savedName != null) {
                put("saved_remote", savedName)
                put("saved_button", buttonName.uppercase())
            }
        }, null)
    }

    private fun registerNetworkWatcher() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (activeSocket == null && app.settings.snapshot.value.isConfigured) {
                        backoffAttempts.set(0)
                        connectNow()
                    }
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        } catch (_: Throwable) {
        }
    }

    private fun unregisterNetworkWatcher() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            networkCallback?.let { cm.unregisterNetworkCallback(it) }
        } catch (_: Throwable) {
        }
        networkCallback = null
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val keepaliveChannel = NotificationChannel(
                CHANNEL_KEEPALIVE,
                "Jarvis Control IR Keepalive",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps your Oppo Reno 16 IR blaster linked to Gemini MCP."
                setShowBadge(false)
            }
            val sweepChannel = NotificationChannel(
                CHANNEL_SWEEP,
                "IR Auto-Sweep Prompts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Opens the live 'IT REACTED!' screen when Jarvis starts pairing."
            }
            nm.createNotificationChannel(keepaliveChannel)
            nm.createNotificationChannel(sweepChannel)
        }
    }

    private fun buildKeepaliveNotification(statusText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_KEEPALIVE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Jarvis Control IR")
            .setContentText(statusText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun startForegroundCompat(statusText: String) {
        val notification = buildKeepaliveNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID_KEEPALIVE,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIF_ID_KEEPALIVE, notification)
        }
    }

    private fun updateNotification(statusText: String) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID_KEEPALIVE, buildKeepaliveNotification(statusText))
        } catch (_: Throwable) {
        }
    }

    private fun postSweepNotification(categoryLabel: String) {
        try {
            val sweepIntent = PendingIntent.getActivity(
                this,
                101,
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(MainActivity.EXTRA_OPEN_SWEEP, true)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notif = NotificationCompat.Builder(this, CHANNEL_SWEEP)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Jarvis IR Sweep Active ($categoryLabel)")
                .setContentText("Point phone at device & tap IT REACTED! when it responds")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(sweepIntent)
                .setFullScreenIntent(sweepIntent, true)
                .build()
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID_SWEEP, notif)
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val CHANNEL_KEEPALIVE = "jarvis_ir_keepalive"
        private const val CHANNEL_SWEEP = "jarvis_ir_sweep"
        private const val NOTIF_ID_KEEPALIVE = 1601
        private const val NOTIF_ID_SWEEP = 1602

        const val ACTION_START = "com.jarvis.controlir.START"
        const val ACTION_RECONNECT = "com.jarvis.controlir.RECONNECT"
        const val ACTION_STOP = "com.jarvis.controlir.STOP"

        fun start(context: Context) {
            val intent = Intent(context, IrKeepaliveService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun reconnect(context: Context) {
            val intent = Intent(context, IrKeepaliveService::class.java).setAction(ACTION_RECONNECT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, IrKeepaliveService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
