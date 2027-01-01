package com.jarvis.controlir.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jarvis.controlir.McpConnectionState
import com.jarvis.controlir.ir.IrCatalog
import com.jarvis.controlir.ir.IrCategory
import com.jarvis.controlir.ir.SavedRemote
import com.jarvis.controlir.ir.SweepPhase
import com.jarvis.controlir.ir.SweepState
import com.jarvis.controlir.ui.components.ColorOsCard
import com.jarvis.controlir.ui.components.IconBadge
import com.jarvis.controlir.ui.components.RepeatableIrSurface
import com.jarvis.controlir.ui.components.StatusPill
import com.jarvis.controlir.ui.components.categoryAccentColor
import com.jarvis.controlir.ui.components.categoryIcon
import com.jarvis.controlir.ui.theme.LocalColorOs
import com.jarvis.controlir.update.ReleaseInfo
import com.jarvis.controlir.update.UpdateUiState

@Composable
fun HomeScreen(
    remotes: List<SavedRemote>,
    connectionState: McpConnectionState,
    hasIrEmitter: Boolean,
    sweepState: SweepState,
    updateState: UpdateUiState,
    onOpenRemote: (SavedRemote) -> Unit,
    onQuickPower: (SavedRemote) -> Unit,
    onAddDevice: () -> Unit,
    onSelectCategoryDirectly: (IrCategory) -> Unit,
    onStartMegaSweepAll: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenActiveSweep: () -> Unit,
    onDownloadUpdate: (ReleaseInfo) -> Unit,
    onInstallUpdate: (java.io.File) -> Unit
) {
    val c = LocalColorOs.current
    val rooms = remember(remotes) { listOf("All") + remotes.map { it.room }.distinct() }
    var selectedRoom by remember { mutableStateOf("All") }
    if (selectedRoom !in rooms) selectedRoom = "All"

    val filtered = remember(remotes, selectedRoom) {
        if (selectedRoom == "All") remotes else remotes.filter { it.room == selectedRoom }
    }

    Scaffold(
        containerColor = c.canvas,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddDevice,
                containerColor = c.accent,
                contentColor = Color.White,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.navigationBarsPadding(),
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add Device", fontWeight = FontWeight.SemiBold) }
            )
        }
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 104.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top ColorOS Header + Live MCP Status Pill
            item(span = { GridItemSpan(2) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Jarvis Control IR",
                            style = MaterialTheme.typography.headlineMedium,
                            color = c.ink
                        )
                        Text(
                            text = "${IrCatalog.totalCodesetCount()}+ Real IR Remotes · ${IrCatalog.totalBrandCount()}+ Brands · 16 Categories",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.muted
                        )
                    }
                    val (dot, bg, txt) = when (connectionState) {
                        McpConnectionState.CONNECTED -> Triple(c.success, c.successSoft, c.success)
                        McpConnectionState.CONNECTING, McpConnectionState.RECONNECTING -> Triple(c.warning, c.warningSoft, c.warning)
                        McpConnectionState.UNCONFIGURED, McpConnectionState.DISCONNECTED -> Triple(c.muted, c.cardAlt, c.muted)
                    }
                    StatusPill(
                        label = connectionState.label,
                        dotColor = dot,
                        bgColor = bg,
                        textColor = txt,
                        onClick = onOpenSettings
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = c.ink)
                    }
                }
            }

            // 1-Tap In-App Self-Updater Banner
            item(span = { GridItemSpan(2) }) {
                AnimatedVisibility(
                    visible = updateState is UpdateUiState.Available ||
                        updateState is UpdateUiState.Downloading ||
                        updateState is UpdateUiState.ReadyToInstall
                ) {
                    UpdateBannerCard(
                        updateState = updateState,
                        onDownload = onDownloadUpdate,
                        onInstall = onInstallUpdate
                    )
                }
            }

            // Active Sweep Banner
            if (sweepState.phase == SweepPhase.RUNNING ||
                sweepState.phase == SweepPhase.PAUSED ||
                sweepState.phase == SweepPhase.VERIFYING
            ) {
                item(span = { GridItemSpan(2) }) {
                    ColorOsCard(
                        containerColor = c.successSoft,
                        borderColor = c.success.copy(alpha = 0.4f),
                        onClick = onOpenActiveSweep
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Rounded.Radar, c.success, size = 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Sweep Active · ${if (sweepState.isAllCategoriesMode) "ALL IR Devices" else sweepState.category.displayName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = c.ink
                                )
                                Text(
                                    text = "Testing ${sweepState.currentCodeset?.brand ?: "..."} — Tap to open IT REACTED!",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.muted
                                )
                            }
                        }
                    }
                }
            }

            // Hardware Emitter Notice (only if device has no IR blaster)
            if (!hasIrEmitter) {
                item(span = { GridItemSpan(2) }) {
                    ColorOsCard(
                        containerColor = c.warningSoft,
                        borderColor = c.warning.copy(alpha = 0.4f),
                        padding = PaddingValues(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.warning)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "No built-in IR blaster detected on this device (hasIrEmitter = false).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink
                            )
                        }
                    }
                }
            }

            // Hero Action Card: "Don't Know the Brand? Auto-Sweep ANY IR Device"
            item(span = { GridItemSpan(2) }) {
                ColorOsCard(
                    containerColor = c.accentSoft,
                    borderColor = c.accent.copy(alpha = 0.35f),
                    padding = PaddingValues(16.dp),
                    onClick = onStartMegaSweepAll
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.AutoFixHigh, c.accent, size = 46.dp, iconSize = 24.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Don't Know the Brand? Sweep Everything",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.ink
                            )
                            Text(
                                text = "Sweeps ${IrCatalog.totalUniqueSweepCount()}+ real IR codes across all 15 categories (old & new brands) — tap IT REACTED! to auto-save.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.muted
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.accent)
                    }
                }
            }

            // My Saved Remotes (shown prominently whenever user has paired remotes)
            if (remotes.isNotEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "My Remotes",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(rooms) { room ->
                                val selected = room == selectedRoom
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) c.ink else c.card,
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (selected) c.ink else c.border
                                    ),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { selectedRoom = room }
                                ) {
                                    Text(
                                        text = room,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) c.canvas else c.muted,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                items(filtered, key = { it.id }) { remote ->
                    RemoteGridCard(
                        remote = remote,
                        onOpen = { onOpenRemote(remote) },
                        onQuickPower = { onQuickPower(remote) }
                    )
                }
            }

            // ALL 16 HARDWARE IR CATEGORIES — RIGHT ON HOME SCREEN (OPPO + HIDDEN!)
            item(span = { GridItemSpan(2) }) {
                Column(modifier = Modifier.padding(top = if (remotes.isNotEmpty()) 6.dp else 2.dp)) {
                    Text(
                        text = "All 16 IR Categories (Oppo + Hidden)",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink
                    )
                    Text(
                        text = "Every Oppo IR Remote device PLUS DSLR Cameras, CCTV, Curtains, Car Audio & Raw Forge",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted
                    )
                }
            }

            items(IrCategory.entries, key = { "cat_${it.id}" }) { cat ->
                val brandCount = remember(cat) {
                    if (cat == IrCategory.RAW) 0 else IrCatalog.brandsForCategory(cat).size
                }
                val profileCount = remember(cat) {
                    if (cat == IrCategory.RAW) 0 else IrCatalog.codesetCountForCategory(cat)
                }
                ColorOsCard(
                    modifier = Modifier.fillMaxWidth(),
                    padding = PaddingValues(15.dp),
                    onClick = { onSelectCategoryDirectly(cat) }
                ) {
                    IconBadge(
                        icon = categoryIcon(cat),
                        tint = categoryAccentColor(cat),
                        size = 42.dp,
                        iconSize = 21.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = cat.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (cat == IrCategory.RAW) {
                            "25-Protocol Forge · Pronto Hex"
                        } else {
                            "$brandCount brands · $profileCount codes"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteGridCard(
    remote: SavedRemote,
    onOpen: () -> Unit,
    onQuickPower: () -> Unit
) {
    val c = LocalColorOs.current
    val tint = categoryAccentColor(remote.category)

    ColorOsCard(
        modifier = Modifier.fillMaxWidth(),
        padding = PaddingValues(16.dp),
        onClick = onOpen
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconBadge(
                icon = categoryIcon(remote.category),
                tint = tint,
                size = 42.dp,
                iconSize = 21.dp
            )
            RepeatableIrSurface(
                onTrigger = onQuickPower,
                shape = CircleShape,
                containerColor = c.cardAlt,
                pressedColor = tint.copy(alpha = 0.2f),
                borderColor = c.border,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = if (remote.category == IrCategory.CAMERA) {
                        Icons.Rounded.CameraAlt
                    } else {
                        Icons.Rounded.PowerSettingsNew
                    },
                    contentDescription = "Quick trigger",
                    tint = if (remote.category == IrCategory.CAMERA) tint else c.danger,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = remote.name,
            style = MaterialTheme.typography.titleMedium,
            color = c.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "${remote.brand} · ${remote.room}",
            style = MaterialTheme.typography.bodyMedium,
            color = c.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (remote.category == IrCategory.AC) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.accentSoft)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (remote.acState.power) {
                        "${remote.acState.tempC}°C · ${remote.acState.mode.label}"
                    } else {
                        "AC Off · ${remote.acState.tempC}°C"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = c.accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun UpdateBannerCard(
    updateState: UpdateUiState,
    onDownload: (ReleaseInfo) -> Unit,
    onInstall: (java.io.File) -> Unit
) {
    val c = LocalColorOs.current
    ColorOsCard(
        containerColor = c.accentSoft,
        borderColor = c.accent.copy(alpha = 0.35f),
        padding = PaddingValues(16.dp)
    ) {
        when (updateState) {
            is UpdateUiState.Available -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.SystemUpdate, c.accent, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update Available · v${updateState.info.versionName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink
                        )
                        Text(
                            text = updateState.info.releaseNotes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onDownload(updateState.info) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text("Update", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            is UpdateUiState.Downloading -> {
                Text(
                    text = "Downloading v${updateState.info.versionName}... ${updateState.progressPct}%",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { updateState.progressPct / 100f },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = c.accent,
                    trackColor = c.card
                )
            }

            is UpdateUiState.ReadyToInstall -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "v${updateState.info.versionName} Ready to Install",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink
                        )
                        Text(
                            text = "Same signature — keeps all remotes & token intact.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.muted
                        )
                    }
                    Button(
                        onClick = { onInstall(updateState.apkFile) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.success)
                    ) {
                        Text("Install", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            else -> Unit
        }
    }
}
