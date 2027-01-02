package com.jarvis.controlir.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Input
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.controlir.ir.AcFanSpeed
import com.jarvis.controlir.ir.AcMode
import com.jarvis.controlir.ir.AcState
import com.jarvis.controlir.ir.IrCatalog
import com.jarvis.controlir.ir.IrCategory
import com.jarvis.controlir.ir.IrCodeset
import com.jarvis.controlir.ir.SavedRemote
import com.jarvis.controlir.ui.components.ColorOsCard
import com.jarvis.controlir.ui.components.IrPulseIndicator
import com.jarvis.controlir.ui.components.RepeatableIrSurface
import com.jarvis.controlir.ui.components.categoryAccentColor
import com.jarvis.controlir.ui.theme.LocalColorOs
import kotlinx.coroutines.delay

@Composable
fun RemoteScreen(
    remote: SavedRemote,
    lastPulseAtMs: Long,
    signalBoost: Int = 1,
    onCycleSignalBoost: () -> Unit = {},
    onBack: () -> Unit,
    onSendButton: (String) -> Unit,
    onSendAcState: (AcState) -> Unit,
    onSwitchCodeset: (IrCodeset) -> Unit,
    onOpenRawLabForRemote: () -> Unit,
    onDeleteRemote: () -> Unit
) {
    val c = LocalColorOs.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val variants = remember(remote.id, remote.category, remote.brand, remote.codesetId) {
        IrCatalog.variantsForSavedRemote(remote)
    }
    val currentVariantIdx = variants.indexOfFirst { it.id.equals(remote.codesetId, ignoreCase = true) }.coerceAtLeast(0)
    val activeCodeset = variants.getOrNull(currentVariantIdx)

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Remote?") },
            text = { Text("Remove '${remote.name}' from Jarvis Control IR and MCP?") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteRemote()
                }) {
                    Text("Delete", color = c.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Crisp Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.ink)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = remote.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${remote.brand} · ${remote.room}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.muted
                )
            }
            Surface(
                shape = CircleShape,
                color = if (signalBoost > 1) c.accentSoft else c.card,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onCycleSignalBoost)
            ) {
                Text(
                    text = if (signalBoost == 1) "1x" else "${signalBoost}x Boost",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (signalBoost > 1) c.accent else c.muted,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            IrPulseIndicator(lastPulseAtMs = lastPulseAtMs)
            IconButton(onClick = { showDeleteConfirm = true }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = c.muted)
            }
        }

        // Sleek 1-Tap Live Variant Switcher (if Power/keys don't respond, switch code in-place without re-pairing!)
        if (variants.size > 1 && activeCodeset != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.card,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val prevIdx = if (currentVariantIdx <= 0) variants.lastIndex else currentVariantIdx - 1
                            onSwitchCodeset(variants[prevIdx])
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous code",
                            tint = c.accent
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Code ${currentVariantIdx + 1}/${variants.size} · ${activeCodeset.variantLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Not reacting? Tap ◀ ▶ to switch code (${activeCodeset.protocolLabel})",
                            fontSize = 10.sp,
                            color = c.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            val nextIdx = (currentVariantIdx + 1) % variants.size
                            onSwitchCodeset(variants[nextIdx])
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next code",
                            tint = c.accent
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (remote.category) {
                IrCategory.AC -> {
                    if (activeCodeset?.hvacProtocol != null) {
                        AcRemoteContent(
                            acState = remote.acState,
                            onApplyAcState = onSendAcState
                        )
                    } else {
                        CompactGridRemoteContent(
                            remote = remote,
                            onSendButton = onSendButton
                        )
                    }
                }
                IrCategory.CAMERA -> CameraRemoteContent(
                    remote = remote,
                    onSendButton = onSendButton
                )
                IrCategory.LED -> LedRemoteContent(
                    remote = remote,
                    onSendButton = onSendButton
                )
                IrCategory.RAW -> RawRemoteContent(
                    remote = remote,
                    onSendButton = onSendButton,
                    onAddRawButton = onOpenRawLabForRemote
                )
                IrCategory.FAN, IrCategory.AUDIO, IrCategory.PURIFIER, IrCategory.VACUUM,
                IrCategory.HEATER, IrCategory.APPLIANCE -> CompactGridRemoteContent(
                    remote = remote,
                    onSendButton = onSendButton
                )
                IrCategory.TV, IrCategory.RECEIVER, IrCategory.PROJECTOR, IrCategory.MEDIA,
                IrCategory.DVD, IrCategory.CCTV ->
                    FullMediaRemoteContent(
                        remote = remote,
                        onSendButton = onSendButton
                    )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// =========================================================================
// TV / RECEIVER / PROJECTOR / MEDIA — Full Ergonomic Control + All Keys
// =========================================================================
@Composable
private fun FullMediaRemoteContent(
    remote: SavedRemote,
    onSendButton: (String) -> Unit
) {
    val c = LocalColorOs.current
    val allButtons = remember(remote) { remote.availableButtons() }
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Control", "Numpad", "All Keys (${allButtons.size})")

    // Top row: Power, Mute, Source/Input
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RepeatableIrSurface(
            onTrigger = { onSendButton("POWER") },
            modifier = Modifier.weight(1f).height(58.dp),
            containerColor = c.dangerSoft,
            pressedColor = c.danger.copy(alpha = 0.25f),
            borderColor = c.danger.copy(alpha = 0.35f)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Power", tint = c.danger)
                Spacer(Modifier.width(6.dp))
                Text("Power", style = MaterialTheme.typography.labelLarge, color = c.danger)
            }
        }
        RepeatableIrSurface(
            onTrigger = { onSendButton("MUTE") },
            modifier = Modifier.weight(1f).height(58.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.VolumeOff, contentDescription = "Mute", tint = c.ink, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Mute", style = MaterialTheme.typography.labelLarge, color = c.ink)
            }
        }
        val thirdKey = when {
            "QUAD" in allButtons -> "QUAD" to "Quad"
            "INPUT" in allButtons -> "INPUT" to "Input"
            "SOURCE" in allButtons -> "SOURCE" to "Source"
            "EPG" in allButtons -> "EPG" to "EPG"
            else -> "MENU" to "Menu"
        }
        RepeatableIrSurface(
            onTrigger = { onSendButton(thirdKey.first) },
            modifier = Modifier.weight(1f).height(58.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.Input, contentDescription = thirdKey.second, tint = c.ink, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(thirdKey.second, style = MaterialTheme.typography.labelLarge, color = c.ink)
            }
        }
    }

    // Crisp ColorOS Tab Selector
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.cardAlt)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEachIndexed { idx, label ->
            val sel = idx == tab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (sel) c.card else Color.Transparent)
                    .clickable { tab = idx }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (sel) c.ink else c.muted,
                    maxLines = 1
                )
            }
        }
    }

    when (tab) {
        0 -> {
            // Vertical Vol/Zoom, Center Nav, and Vertical Ch/Focus Rockers with smooth hold-repeat!
            val isCctv = remote.category == IrCategory.CCTV
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Rocker: VOL (or ZOOM for CCTV/PTZ)
                ColorOsCard(
                    modifier = Modifier.weight(1f),
                    padding = PaddingValues(8.dp),
                    shape = RoundedCornerShape(26.dp)
                ) {
                    RepeatableIrSurface(
                        onTrigger = { onSendButton(if (isCctv) "ZOOM_IN" else "VOL_UP") },
                        repeatable = true,
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                        containerColor = c.cardAlt,
                        borderColor = Color.Transparent,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Up", tint = c.ink)
                    }
                    Text(
                        text = if (isCctv) "ZOOM" else "VOL",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                    )
                    RepeatableIrSurface(
                        onTrigger = { onSendButton(if (isCctv) "ZOOM_OUT" else "VOL_DOWN") },
                        repeatable = true,
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                        containerColor = c.cardAlt,
                        borderColor = Color.Transparent,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Down", tint = c.ink)
                    }
                }

                // Center Quick Keys (Home, Menu, Info/Rec)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RepeatableIrSurface(
                        onTrigger = { onSendButton(if (isCctv && "REC" in allButtons) "REC" else if ("HOME" in allButtons) "HOME" else "MENU") },
                        modifier = Modifier.fillMaxWidth().height(54.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Home, contentDescription = null, tint = c.ink, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (isCctv && "REC" in allButtons) "Rec" else "Home", style = MaterialTheme.typography.labelLarge, color = c.ink)
                        }
                    }
                    RepeatableIrSurface(
                        onTrigger = { onSendButton("MENU") },
                        modifier = Modifier.fillMaxWidth().height(54.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Menu, contentDescription = "Menu", tint = c.ink, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Menu", style = MaterialTheme.typography.labelLarge, color = c.ink)
                        }
                    }
                    RepeatableIrSurface(
                        onTrigger = { onSendButton(if ("INFO" in allButtons) "INFO" else "EXIT") },
                        modifier = Modifier.fillMaxWidth().height(54.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Info, contentDescription = "Info", tint = c.ink, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if ("INFO" in allButtons) "Info" else "Exit", style = MaterialTheme.typography.labelLarge, color = c.ink)
                        }
                    }
                }

                // Right Rocker: CH (or Keystone for Projector, Focus for CCTV/PTZ)
                ColorOsCard(
                    modifier = Modifier.weight(1f),
                    padding = PaddingValues(8.dp),
                    shape = RoundedCornerShape(26.dp)
                ) {
                    val topKey = when {
                        remote.category == IrCategory.PROJECTOR -> "KEYSTONE_UP"
                        isCctv -> "FOCUS_FAR"
                        else -> "CH_UP"
                    }
                    val botKey = when {
                        remote.category == IrCategory.PROJECTOR -> "KEYSTONE_DOWN"
                        isCctv -> "FOCUS_NEAR"
                        else -> "CH_DOWN"
                    }
                    RepeatableIrSurface(
                        onTrigger = { onSendButton(topKey) },
                        repeatable = true,
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                        containerColor = c.cardAlt,
                        borderColor = Color.Transparent,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = topKey, tint = c.ink)
                    }
                    Text(
                        text = when {
                            remote.category == IrCategory.PROJECTOR -> "KEY"
                            isCctv -> "FOCUS"
                            else -> "CH"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                    )
                    RepeatableIrSurface(
                        onTrigger = { onSendButton(botKey) },
                        repeatable = true,
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                        containerColor = c.cardAlt,
                        borderColor = Color.Transparent,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = botKey, tint = c.ink)
                    }
                }
            }

            // Sculpted Circular ColorOS D-Pad with OK Center
            ColorOsCard(
                modifier = Modifier.fillMaxWidth(),
                padding = PaddingValues(18.dp),
                shape = RoundedCornerShape(28.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RepeatableIrSurface(
                        onTrigger = { onSendButton("UP") },
                        repeatable = true,
                        modifier = Modifier.size(width = 88.dp, height = 56.dp),
                        containerColor = c.cardAlt,
                        borderColor = Color.Transparent,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up", tint = c.ink, modifier = Modifier.size(28.dp))
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RepeatableIrSurface(
                            onTrigger = { onSendButton("LEFT") },
                            repeatable = true,
                            modifier = Modifier.size(width = 76.dp, height = 76.dp),
                            containerColor = c.cardAlt,
                            borderColor = Color.Transparent,
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Left", tint = c.ink, modifier = Modifier.size(28.dp))
                        }
                        RepeatableIrSurface(
                            onTrigger = { onSendButton("OK") },
                            modifier = Modifier.size(84.dp),
                            containerColor = c.accent,
                            pressedColor = c.accent.copy(alpha = 0.8f),
                            borderColor = Color.Transparent,
                            shape = CircleShape
                        ) {
                            Text("OK", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        RepeatableIrSurface(
                            onTrigger = { onSendButton("RIGHT") },
                            repeatable = true,
                            modifier = Modifier.size(width = 76.dp, height = 76.dp),
                            containerColor = c.cardAlt,
                            borderColor = Color.Transparent,
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Right", tint = c.ink, modifier = Modifier.size(28.dp))
                        }
                    }
                    RepeatableIrSurface(
                        onTrigger = { onSendButton("DOWN") },
                        repeatable = true,
                        modifier = Modifier.size(width = 88.dp, height = 56.dp),
                        containerColor = c.cardAlt,
                        borderColor = Color.Transparent,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down", tint = c.ink, modifier = Modifier.size(28.dp))
                    }
                }
            }

            // Back + Exit Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RepeatableIrSurface(
                    onTrigger = { onSendButton("BACK") },
                    modifier = Modifier.weight(1f).height(52.dp)
                ) {
                    Text("Back", style = MaterialTheme.typography.labelLarge, color = c.ink)
                }
                RepeatableIrSurface(
                    onTrigger = { onSendButton(if ("EXIT" in allButtons) "EXIT" else "HOME") },
                    modifier = Modifier.weight(1f).height(52.dp)
                ) {
                    Text("Exit", style = MaterialTheme.typography.labelLarge, color = c.ink)
                }
            }
        }

        1 -> {
            // 0-9 Numpad + Color Keys + Transport
            val numRows = listOf(
                listOf("NUM_1" to "1", "NUM_2" to "2", "NUM_3" to "3"),
                listOf("NUM_4" to "4", "NUM_5" to "5", "NUM_6" to "6"),
                listOf("NUM_7" to "7", "NUM_8" to "8", "NUM_9" to "9"),
                listOf("BACK" to "Back", "NUM_0" to "0", "OK" to "OK")
            )
            numRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { (key, label) ->
                        RepeatableIrSurface(
                            onTrigger = { onSendButton(key) },
                            modifier = Modifier.weight(1f).height(60.dp)
                        ) {
                            Text(label, style = MaterialTheme.typography.titleLarge, color = c.ink)
                        }
                    }
                }
            }
            // Color Keys
            if ("RED" in allButtons) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(
                        "RED" to Color(0xFFEF4444),
                        "GREEN" to Color(0xFF22C55E),
                        "YELLOW" to Color(0xFFEAB308),
                        "BLUE" to Color(0xFF3B82F6)
                    ).forEach { (k, col) ->
                        RepeatableIrSurface(
                            onTrigger = { onSendButton(k) },
                            modifier = Modifier.weight(1f).height(44.dp),
                            containerColor = col.copy(alpha = 0.16f),
                            pressedColor = col.copy(alpha = 0.35f),
                            borderColor = col.copy(alpha = 0.4f)
                        ) {
                            Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(col))
                        }
                    }
                }
            }
        }

        else -> {
            // Full Button Matrix — literally EVERY single key supported by this codeset!
            ButtonGridMatrix(buttons = allButtons, onSendButton = onSendButton)
        }
    }
}

// =========================================================================
// AIR CONDITIONER — Full Stateful HVAC Thermostat Controller
// =========================================================================
@Composable
private fun AcRemoteContent(
    acState: AcState,
    onApplyAcState: (AcState) -> Unit
) {
    val c = LocalColorOs.current
    val activeTint = when (acState.mode) {
        AcMode.COOL -> Color(0xFF0EA5E9)
        AcMode.HEAT -> Color(0xFFF97316)
        AcMode.DRY -> Color(0xFF8B5CF6)
        AcMode.FAN -> Color(0xFF14B8A6)
        AcMode.AUTO -> c.accent
    }

    // Hero Thermostat Card
    ColorOsCard(
        modifier = Modifier.fillMaxWidth(),
        padding = PaddingValues(24.dp),
        shape = RoundedCornerShape(28.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (acState.power) "${acState.mode.label.uppercase()} MODE" else "AC POWER OFF",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (acState.power) activeTint else c.muted,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Fan: ${acState.fan.label} · Swing: ${if (acState.swing) "On" else "Off"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.muted
                )
            }
            RepeatableIrSurface(
                onTrigger = { onApplyAcState(acState.copy(power = !acState.power)) },
                shape = CircleShape,
                containerColor = if (acState.power) c.dangerSoft else c.successSoft,
                borderColor = if (acState.power) c.danger.copy(alpha = 0.4f) else c.success.copy(alpha = 0.4f),
                modifier = Modifier.size(54.dp)
            ) {
                Icon(
                    Icons.Rounded.PowerSettingsNew,
                    contentDescription = "AC Power",
                    tint = if (acState.power) c.danger else c.success,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            RepeatableIrSurface(
                onTrigger = {
                    onApplyAcState(acState.copy(power = true, tempC = (acState.tempC - 1).coerceIn(16, 30)))
                },
                repeatable = true,
                shape = CircleShape,
                containerColor = c.cardAlt,
                borderColor = Color.Transparent,
                modifier = Modifier.size(64.dp)
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Cooler", tint = c.ink, modifier = Modifier.size(28.dp))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${acState.tempC}°C",
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (acState.power) c.ink else c.muted
                )
                Text("16°C – 30°C", style = MaterialTheme.typography.labelSmall, color = c.muted)
            }

            RepeatableIrSurface(
                onTrigger = {
                    onApplyAcState(acState.copy(power = true, tempC = (acState.tempC + 1).coerceIn(16, 30)))
                },
                repeatable = true,
                shape = CircleShape,
                containerColor = c.cardAlt,
                borderColor = Color.Transparent,
                modifier = Modifier.size(64.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Warmer", tint = c.ink, modifier = Modifier.size(28.dp))
            }
        }
    }

    // Operating Mode Selector
    ColorOsCard(modifier = Modifier.fillMaxWidth()) {
        Text("Mode", style = MaterialTheme.typography.labelLarge, color = c.muted)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AcMode.entries.forEach { m ->
                val sel = acState.mode == m && acState.power
                RepeatableIrSurface(
                    onTrigger = { onApplyAcState(acState.copy(power = true, mode = m)) },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    containerColor = if (sel) activeTint else c.cardAlt,
                    borderColor = Color.Transparent
                ) {
                    Text(
                        text = m.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (sel) Color.White else c.ink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("Fan Speed", style = MaterialTheme.typography.labelLarge, color = c.muted)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AcFanSpeed.entries.forEach { f ->
                val sel = acState.fan == f && acState.power
                RepeatableIrSurface(
                    onTrigger = { onApplyAcState(acState.copy(power = true, fan = f)) },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    containerColor = if (sel) c.ink else c.cardAlt,
                    borderColor = Color.Transparent
                ) {
                    Text(
                        text = f.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (sel) c.canvas else c.ink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Vertical Vane Swing", style = MaterialTheme.typography.titleMedium, color = c.ink)
                Text("Sends full stateful HVAC frame immediately", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
            Switch(
                checked = acState.swing,
                onCheckedChange = { onApplyAcState(acState.copy(power = true, swing = it)) }
            )
        }
    }

    // One-Tap Comfort Presets
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        listOf(
            Triple("Turbo 18°", 18, AcFanSpeed.HIGH),
            Triple("Chill 22°", 22, AcFanSpeed.MED),
            Triple("Comfort 24°", 24, AcFanSpeed.AUTO),
            Triple("Eco 26°", 26, AcFanSpeed.LOW)
        ).forEach { (label, temp, fan) ->
            RepeatableIrSurface(
                onTrigger = {
                    onApplyAcState(acState.copy(power = true, mode = AcMode.COOL, tempC = temp, fan = fan))
                },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = c.ink, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// =========================================================================
// CAMERA — DSLR & Mirrorless Shutter Studio + Built-in Intervalometer
// =========================================================================
@Composable
private fun CameraRemoteContent(
    remote: SavedRemote,
    onSendButton: (String) -> Unit
) {
    val c = LocalColorOs.current
    val tint = categoryAccentColor(IrCategory.CAMERA)
    val allButtons = remember(remote) { remote.availableButtons() }

    var intervalSec by remember { mutableIntStateOf(5) }
    var targetShots by remember { mutableIntStateOf(10) }
    var intervalRunning by remember { mutableStateOf(false) }
    var shotsFired by remember { mutableIntStateOf(0) }

    LaunchedEffect(intervalRunning, intervalSec, targetShots) {
        if (!intervalRunning) return@LaunchedEffect
        shotsFired = 0
        while (intervalRunning && shotsFired < targetShots) {
            onSendButton("SHUTTER")
            shotsFired++
            if (shotsFired < targetShots) {
                delay(intervalSec * 1000L)
            }
        }
        intervalRunning = false
    }

    ColorOsCard(
        modifier = Modifier.fillMaxWidth(),
        padding = PaddingValues(28.dp),
        shape = RoundedCornerShape(28.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "DSLR & Mirrorless IR Trigger",
                style = MaterialTheme.typography.labelLarge,
                color = c.muted
            )
            Spacer(Modifier.height(20.dp))
            RepeatableIrSurface(
                onTrigger = { onSendButton("SHUTTER") },
                shape = CircleShape,
                containerColor = tint,
                pressedColor = tint.copy(alpha = 0.78f),
                borderColor = Color.Transparent,
                modifier = Modifier.size(152.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = "Shutter", tint = Color.White, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("SHUTTER", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if ("SHUTTER_2S" in allButtons) {
                    RepeatableIrSurface(
                        onTrigger = { onSendButton("SHUTTER_2S") },
                        modifier = Modifier.weight(1f).height(58.dp),
                        containerColor = c.cardAlt,
                        borderColor = Color.Transparent
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Timer, contentDescription = null, tint = tint)
                            Spacer(Modifier.width(6.dp))
                            Text("2s Delay", style = MaterialTheme.typography.labelLarge, color = c.ink)
                        }
                    }
                }
                if ("VIDEO_REC" in allButtons) {
                    RepeatableIrSurface(
                        onTrigger = { onSendButton("VIDEO_REC") },
                        modifier = Modifier.weight(1f).height(58.dp),
                        containerColor = c.dangerSoft,
                        borderColor = c.danger.copy(alpha = 0.35f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.FiberManualRecord, contentDescription = null, tint = c.danger)
                            Spacer(Modifier.width(6.dp))
                            Text("Video Rec", style = MaterialTheme.typography.labelLarge, color = c.danger)
                        }
                    }
                }
            }
        }
    }

    // Built-in Hardware IR Intervalometer (Time-Lapse!)
    ColorOsCard(modifier = Modifier.fillMaxWidth()) {
        Text("Intervalometer / Time-Lapse", style = MaterialTheme.typography.titleMedium, color = c.ink)
        Text(
            text = if (intervalRunning) "Shooting $shotsFired / $targetShots every ${intervalSec}s..." else "Automatically fires IR shutter on schedule",
            style = MaterialTheme.typography.bodyMedium,
            color = c.muted
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Interval: ${intervalSec}s", style = MaterialTheme.typography.labelLarge, color = c.ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 5, 10, 30).forEach { s ->
                    Surface(
                        shape = CircleShape,
                        color = if (intervalSec == s) tint else c.cardAlt,
                        modifier = Modifier.clip(CircleShape).clickable(enabled = !intervalRunning) { intervalSec = s }
                    ) {
                        Text(
                            "${s}s",
                            color = if (intervalSec == s) Color.White else c.ink,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Shots: $targetShots", style = MaterialTheme.typography.labelLarge, color = c.ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 25, 50).forEach { n ->
                    Surface(
                        shape = CircleShape,
                        color = if (targetShots == n) c.ink else c.cardAlt,
                        modifier = Modifier.clip(CircleShape).clickable(enabled = !intervalRunning) { targetShots = n }
                    ) {
                        Text(
                            "$n",
                            color = if (targetShots == n) c.canvas else c.ink,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { intervalRunning = !intervalRunning },
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = if (intervalRunning) c.danger else tint),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(
                text = if (intervalRunning) "Stop Intervalometer ($shotsFired/$targetShots)" else "Start Intervalometer",
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    val extraButtons = allButtons.filterNot { it in setOf("SHUTTER", "SHUTTER_2S", "VIDEO_REC") }
    if (extraButtons.isNotEmpty()) {
        ButtonGridMatrix(buttons = extraButtons, onSendButton = onSendButton)
    }
}

// =========================================================================
// RGB LED STRIPS & LAMPS — Full 24-Key & 44-Key Color Palette
// =========================================================================
@Composable
private fun LedRemoteContent(
    remote: SavedRemote,
    onSendButton: (String) -> Unit
) {
    val c = LocalColorOs.current
    val allButtons = remember(remote) { remote.availableButtons() }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RepeatableIrSurface(
            onTrigger = { onSendButton("ON") },
            modifier = Modifier.weight(1f).height(56.dp),
            containerColor = c.successSoft,
            borderColor = c.success.copy(alpha = 0.4f)
        ) { Text("ON", style = MaterialTheme.typography.titleMedium, color = c.success) }
        RepeatableIrSurface(
            onTrigger = { onSendButton("OFF") },
            modifier = Modifier.weight(1f).height(56.dp),
            containerColor = c.dangerSoft,
            borderColor = c.danger.copy(alpha = 0.4f)
        ) { Text("OFF", style = MaterialTheme.typography.titleMedium, color = c.danger) }
        RepeatableIrSurface(
            onTrigger = { onSendButton("BRIGHT_UP") },
            repeatable = true,
            modifier = Modifier.weight(1f).height(56.dp)
        ) { Text("Bright +", style = MaterialTheme.typography.labelLarge, color = c.ink) }
        RepeatableIrSurface(
            onTrigger = { onSendButton("BRIGHT_DOWN") },
            repeatable = true,
            modifier = Modifier.weight(1f).height(56.dp)
        ) { Text("Bright -", style = MaterialTheme.typography.labelLarge, color = c.ink) }
    }

    val colorSwatches = listOf(
        "RED" to Color(0xFFEF4444), "GREEN" to Color(0xFF22C55E), "BLUE" to Color(0xFF3B82F6), "WHITE" to Color(0xFFF8FAFC),
        "ORANGE" to Color(0xFFF97316), "LIGHT_GREEN" to Color(0xFF4ADE80), "DARK_BLUE" to Color(0xFF1D4ED8), "WARM_WHITE" to Color(0xFFFEF3C7),
        "AMBER" to Color(0xFFF59E0B), "CYAN" to Color(0xFF06B6D4), "PURPLE" to Color(0xFF8B5CF6), "COOL_WHITE" to Color(0xFFE0F2FE),
        "YELLOW" to Color(0xFFEAB308), "TEAL" to Color(0xFF14B8A6), "MAGENTA" to Color(0xFFD946EF), "PINK" to Color(0xFFEC4899)
    ).filter { it.first in allButtons }

    if (colorSwatches.isNotEmpty()) {
        ColorOsCard(modifier = Modifier.fillMaxWidth()) {
            Text("Colors", style = MaterialTheme.typography.labelLarge, color = c.muted)
            Spacer(Modifier.height(10.dp))
            colorSwatches.chunked(4).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { (key, col) ->
                        RepeatableIrSurface(
                            onTrigger = { onSendButton(key) },
                            modifier = Modifier.weight(1f).aspectRatio(1.35f),
                            containerColor = col,
                            pressedColor = col.copy(alpha = 0.7f),
                            borderColor = c.border,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            val isLight = key == "WHITE" || key == "WARM_WHITE" || key == "COOL_WHITE" || key == "YELLOW"
                            Text(
                                text = key.replace("_", " ").take(6),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLight) Color(0xFF11141D) else Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }

    val remaining = allButtons.filterNot { btn ->
        btn in setOf("ON", "OFF", "POWER", "BRIGHT_UP", "BRIGHT_DOWN") || colorSwatches.any { it.first == btn }
    }
    if (remaining.isNotEmpty()) {
        ButtonGridMatrix(buttons = remaining, onSendButton = onSendButton)
    }
}

@Composable
private fun CompactGridRemoteContent(
    remote: SavedRemote,
    onSendButton: (String) -> Unit
) {
    val c = LocalColorOs.current
    val all = remember(remote) { remote.availableButtons() }
    RepeatableIrSurface(
        onTrigger = { onSendButton("POWER") },
        modifier = Modifier.fillMaxWidth().height(64.dp),
        containerColor = c.dangerSoft,
        borderColor = c.danger.copy(alpha = 0.4f),
        shape = RoundedCornerShape(22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Power", tint = c.danger)
            Spacer(Modifier.width(8.dp))
            Text("POWER", style = MaterialTheme.typography.titleMedium, color = c.danger)
        }
    }
    ButtonGridMatrix(buttons = all.filterNot { it == "POWER" }, onSendButton = onSendButton)
}

@Composable
private fun RawRemoteContent(
    remote: SavedRemote,
    onSendButton: (String) -> Unit,
    onAddRawButton: () -> Unit
) {
    val c = LocalColorOs.current
    if (remote.customButtons.isEmpty()) {
        ColorOsCard(modifier = Modifier.fillMaxWidth()) {
            Text("No custom buttons saved yet.", style = MaterialTheme.typography.bodyLarge, color = c.muted)
        }
    } else {
        ButtonGridMatrix(buttons = remote.customButtons.map { it.name }, onSendButton = onSendButton)
    }
    Button(
        onClick = onAddRawButton,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.accent),
        modifier = Modifier.fillMaxWidth().height(52.dp)
    ) {
        Icon(Icons.Rounded.Tune, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Add Custom Button in Raw IR Lab", color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ButtonGridMatrix(
    buttons: List<String>,
    onSendButton: (String) -> Unit
) {
    val c = LocalColorOs.current
    val repeatableKeys = setOf("VOL_UP", "VOL_DOWN", "CH_UP", "CH_DOWN", "UP", "DOWN", "LEFT", "RIGHT", "BRIGHT_UP", "BRIGHT_DOWN", "BASS_UP", "BASS_DOWN")
    buttons.chunked(3).forEach { row ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            row.forEach { btn ->
                RepeatableIrSurface(
                    onTrigger = { onSendButton(btn) },
                    repeatable = btn in repeatableKeys,
                    modifier = Modifier.weight(1f).height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = btn.replace("_", " "),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.ink,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
