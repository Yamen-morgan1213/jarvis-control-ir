package com.jarvis.controlir.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jarvis.controlir.BuildConfig
import com.jarvis.controlir.McpConnectionState
import com.jarvis.controlir.data.AppSettingsSnapshot
import com.jarvis.controlir.ir.IrCarrierRangeInfo
import com.jarvis.controlir.ir.IrCatalog
import com.jarvis.controlir.ui.components.ColorOsCard
import com.jarvis.controlir.ui.theme.LocalColorOs
import com.jarvis.controlir.update.ReleaseInfo
import com.jarvis.controlir.update.UpdateUiState

@Composable
fun SettingsScreen(
    settings: AppSettingsSnapshot,
    connectionState: McpConnectionState,
    lastConnectionMessage: String,
    hasIrEmitter: Boolean,
    carrierRanges: List<IrCarrierRangeInfo>,
    updateState: UpdateUiState,
    onBack: () -> Unit,
    onSaveConnection: (relayUrl: String, tokenOrMcpUrl: String, deviceName: String) -> Unit,
    onToggleKeepalive: (Boolean) -> Unit,
    onReconnectNow: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (ReleaseInfo) -> Unit,
    onInstallUpdate: (java.io.File) -> Unit
) {
    val c = LocalColorOs.current
    val context = LocalContext.current

    var relayUrl by remember(settings.relayUrl) { mutableStateOf(settings.relayUrl) }
    var tokenInput by remember(settings.secretToken) { mutableStateOf(settings.secretToken) }
    var deviceName by remember(settings.deviceName) { mutableStateOf(settings.deviceName) }

    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val batteryExempt = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    val overlayAllowed = Settings.canDrawOverlays(context)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.ink)
            }
            Column {
                Text("MCP & Hardware Settings", style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text("ColorOS 16 Keepalive · Permanent Gemini MCP Link", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
        }

        // Live MCP Connection Status + Copy Permanent Gemini URL
        ColorOsCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("MCP Relay Status: ${connectionState.label}", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(lastConnectionMessage, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
                IconButton(onClick = onReconnectNow) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reconnect", tint = c.accent)
                }
            }

            if (settings.isConfigured) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Gemini MCP URL", settings.mcpUrl))
                        Toast.makeText(context, "Permanent Gemini MCP URL copied!", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Copy Permanent Gemini MCP URL", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Connection Credentials Card
        ColorOsCard(modifier = Modifier.fillMaxWidth()) {
            Text("Shared Secret Token & Relay", style = MaterialTheme.typography.titleMedium, color = c.ink)
            Text(
                text = "Paste your Secret Token OR the full Gemini MCP URL — multiple IR phones sharing this token join the same pool with automatic failover.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                label = { Text("Secret Token or Full MCP URL") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = relayUrl,
                onValueChange = { relayUrl = it },
                label = { Text("Cloudflare Worker URL") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = deviceName,
                onValueChange = { deviceName = it },
                label = { Text("Phone Name (visible to Gemini)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    onSaveConnection(relayUrl, tokenInput, deviceName)
                    Toast.makeText(context, "Saved & reconnecting to MCP relay", Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("Save & Connect", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }

        // ColorOS 16 Bulletproof Keepalive Setup Helper
        ColorOsCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Always-On Keepalive Service", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text("START_STICKY + 15s WebSocket ping/pong", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
                Switch(checked = settings.keepaliveEnabled, onCheckedChange = onToggleKeepalive)
            }

            Spacer(Modifier.height(14.dp))
            Text("ColorOS 16 Setup Helper (1-Tap)", style = MaterialTheme.typography.labelLarge, color = c.muted)
            Spacer(Modifier.height(10.dp))

            OutlinedButton(
                onClick = {
                    try {
                        val intent = Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                    } catch (_: Throwable) {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (batteryExempt) "Battery Exemption Enabled ✓" else "1-Tap ColorOS Battery Exemption",
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(intent)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.Layers, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (overlayAllowed) "Floating Sweep Overlay Enabled ✓" else "Enable Floating 'IT REACTED!' Overlay",
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(intent)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.SettingsApplications, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("ColorOS Auto-Launch & Background Settings", fontWeight = FontWeight.SemiBold)
            }
        }

        // Hardware Diagnostics Card
        ColorOsCard(modifier = Modifier.fillMaxWidth()) {
            Text("IR Blaster Hardware Diagnostics", style = MaterialTheme.typography.titleMedium, color = c.ink)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})",
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted
            )
            Text(
                text = "ConsumerIrManager.hasIrEmitter(): $hasIrEmitter",
                style = MaterialTheme.typography.bodyMedium,
                color = if (hasIrEmitter) c.success else c.danger,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Carrier Ranges: " + if (carrierRanges.isEmpty()) "Unavailable" else carrierRanges.joinToString(", ") {
                    "${it.minHz}–${it.maxHz} Hz"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted
            )
            val assetDbOk = remember { com.jarvis.controlir.ir.IrAssetDatabase.isLoaded() }
            val assetSource = remember { com.jarvis.controlir.ir.IrAssetDatabase.loadedSource }
            val assetErr = remember { com.jarvis.controlir.ir.IrAssetDatabase.lastLoadError }
            Text(
                text = "Offline IR Database: ${if (assetDbOk) "ACTIVE ✓" else "FALLBACK"} · ${IrCatalog.totalCodesetCount()}+ real profiles (${IrCatalog.totalUniqueSweepCount()}+ unique sweep) · ${IrCatalog.totalBrandCount()}+ brands · all 16 categories",
                style = MaterialTheme.typography.bodyMedium,
                color = if (assetDbOk) c.success else c.danger,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (assetErr != null) "DB Status: $assetErr" else "Asset Pack: $assetSource",
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted
            )
        }

        // 1-Tap In-App Self-Updater Card
        ColorOsCard(modifier = Modifier.fillMaxWidth()) {
            Text("App Updates (1-Tap Self-Updater)", style = MaterialTheme.typography.titleMedium, color = c.ink)
            Text(
                text = "Installed: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) · ${BuildConfig.GITHUB_REPO}",
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted
            )
            Spacer(Modifier.height(12.dp))
            when (updateState) {
                is UpdateUiState.Checking -> Text("Checking GitHub Releases & Worker...", color = c.accent)
                is UpdateUiState.UpToDate -> Text("You're on the latest version ✓", color = c.success, fontWeight = FontWeight.SemiBold)
                is UpdateUiState.Available -> {
                    Button(
                        onClick = { onDownloadUpdate(updateState.info) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Download & Install v${updateState.info.versionName}", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
                is UpdateUiState.Downloading -> {
                    Text("Downloading v${updateState.info.versionName}... ${updateState.progressPct}%", color = c.ink)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { updateState.progressPct / 100f },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                    )
                }
                is UpdateUiState.ReadyToInstall -> {
                    Button(
                        onClick = { onInstallUpdate(updateState.apkFile) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.success),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Tap to Install v${updateState.info.versionName}", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
                is UpdateUiState.Error -> Text(updateState.message, color = c.danger)
                UpdateUiState.Idle -> Unit
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onCheckUpdates,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Text("Check for Updates Now", fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
