package com.jarvis.controlir.data

import android.content.Context
import android.os.Build
import com.jarvis.controlir.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class AppSettingsSnapshot(
    val relayUrl: String,
    val secretToken: String,
    val deviceName: String,
    val deviceId: String,
    val keepaliveEnabled: Boolean,
    val signalBoost: Int = 1
) {
    val cleanBaseUrl: String
        get() = relayUrl.trim().trimEnd('/')

    val isConfigured: Boolean
        get() = cleanBaseUrl.startsWith("https://") && secretToken.trim().length >= 8

    val mcpUrl: String
        get() = if (isConfigured) "$cleanBaseUrl/mcp/${secretToken.trim()}" else ""

    val wsUrl: String
        get() {
            if (!isConfigured) return ""
            val wsBase = cleanBaseUrl
                .replaceFirst("https://", "wss://")
                .replaceFirst("http://", "ws://")
            return "$wsBase/ws/${secretToken.trim()}"
        }

    val updatesUrl: String
        get() = if (isConfigured) "$cleanBaseUrl/updates/${secretToken.trim()}" else ""
}

class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_ir_settings", Context.MODE_PRIVATE)

    private val _snapshot = MutableStateFlow(loadInitial())
    val snapshot: StateFlow<AppSettingsSnapshot> = _snapshot.asStateFlow()

    private fun loadInitial(): AppSettingsSnapshot {
        val existingId = prefs.getString(KEY_DEVICE_ID, null)
        val deviceId = if (!existingId.isNullOrBlank()) {
            existingId
        } else {
            val generated = "ir_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
            generated
        }

        val defaultName = buildString {
            val mfg = Build.MANUFACTURER?.trim().orEmpty()
            val model = Build.MODEL?.trim().orEmpty()
            if (model.isNotEmpty()) {
                if (mfg.isNotEmpty() && !model.startsWith(mfg, ignoreCase = true)) {
                    append(mfg.replaceFirstChar { it.uppercase() }).append(' ')
                }
                append(model)
            } else {
                append("Oppo Reno 16 5G")
            }
        }

        val relay = prefs.getString(KEY_RELAY_URL, null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.DEFAULT_RELAY_URL

        // Seed prelinked token ONLY if user hasn't saved one yet (preserves token across APK updates!)
        val savedToken = prefs.getString(KEY_SECRET_TOKEN, null)?.trim().orEmpty()
        val token = if (savedToken.isNotEmpty()) {
            savedToken
        } else {
            val prelinked = BuildConfig.PRELINKED_TOKEN.trim()
            if (prelinked.isNotEmpty()) {
                prefs.edit().putString(KEY_SECRET_TOKEN, prelinked).apply()
            }
            prelinked
        }

        val name = prefs.getString(KEY_DEVICE_NAME, null)?.takeIf { it.isNotBlank() } ?: defaultName
        val keepalive = prefs.getBoolean(KEY_KEEPALIVE, true)
        val boost = prefs.getInt(KEY_SIGNAL_BOOST, 1).coerceIn(1, 3)

        return AppSettingsSnapshot(
            relayUrl = relay,
            secretToken = token,
            deviceName = name,
            deviceId = deviceId,
            keepaliveEnabled = keepalive,
            signalBoost = boost
        )
    }

    /**
     * Accepts either a raw Secret Token OR a full permanent Gemini MCP URL
     * (e.g. "https://jarvis-control-ir-relay.yamenebrahim01.workers.dev/mcp/<TOKEN>")
     * and parses both relayUrl and secretToken cleanly.
     */
    fun saveConnection(relayOrBlank: String?, tokenOrMcpUrl: String) {
        val raw = tokenOrMcpUrl.trim()
        var nextRelay = relayOrBlank?.trim()?.takeIf { it.isNotBlank() } ?: _snapshot.value.relayUrl
        var nextToken = raw

        if (raw.startsWith("https://") || raw.startsWith("http://")) {
            val mcpIdx = raw.indexOf("/mcp/")
            val wsIdx = raw.indexOf("/ws/")
            val splitIdx = when {
                mcpIdx > 0 -> mcpIdx
                wsIdx > 0 -> wsIdx
                else -> -1
            }
            if (splitIdx > 0) {
                nextRelay = raw.substring(0, splitIdx)
                val prefixLen = if (mcpIdx > 0) 5 else 4
                nextToken = raw.substring(splitIdx + prefixLen).substringBefore("/").substringBefore("?").trim()
            }
        }

        prefs.edit()
            .putString(KEY_RELAY_URL, nextRelay.trimEnd('/'))
            .putString(KEY_SECRET_TOKEN, nextToken)
            .apply()

        _snapshot.value = _snapshot.value.copy(
            relayUrl = nextRelay.trimEnd('/'),
            secretToken = nextToken
        )
    }

    fun saveDeviceName(name: String) {
        val clean = name.trim().ifBlank { "Oppo Reno 16 5G" }
        prefs.edit().putString(KEY_DEVICE_NAME, clean).apply()
        _snapshot.value = _snapshot.value.copy(deviceName = clean)
    }

    fun setKeepaliveEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEPALIVE, enabled).apply()
        _snapshot.value = _snapshot.value.copy(keepaliveEnabled = enabled)
    }

    fun setSignalBoost(boost: Int) {
        val clamped = boost.coerceIn(1, 3)
        prefs.edit().putInt(KEY_SIGNAL_BOOST, clamped).apply()
        _snapshot.value = _snapshot.value.copy(signalBoost = clamped)
    }

    companion object {
        private const val KEY_RELAY_URL = "relay_url"
        private const val KEY_SECRET_TOKEN = "secret_token"
        private const val KEY_DEVICE_NAME = "device_name"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_KEEPALIVE = "keepalive_enabled"
        private const val KEY_SIGNAL_BOOST = "signal_boost"
    }
}
