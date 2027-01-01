package com.jarvis.controlir.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.controlir.ir.SavedRemote
import com.jarvis.controlir.ir.SweepController
import com.jarvis.controlir.ir.SweepPhase
import com.jarvis.controlir.ir.SweepState
import com.jarvis.controlir.ui.components.ColorOsCard
import com.jarvis.controlir.ui.components.RepeatableIrSurface
import com.jarvis.controlir.ui.theme.LocalColorOs
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun SweepScreen(
    sweepState: SweepState,
    controller: SweepController,
    onBack: () -> Unit,
    onLockedAndOpen: (SavedRemote) -> Unit
) {
    val c = LocalColorOs.current
    val cs = sweepState.currentCodeset

    var pulseBloom by remember { mutableStateOf(false) }
    LaunchedEffect(sweepState.pulseCounter) {
        if (sweepState.pulseCounter > 0) {
            pulseBloom = true
            delay(220L)
            pulseBloom = false
        }
    }
    val ringScale by animateFloatAsState(
        targetValue = if (pulseBloom) 1.15f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sweep_ring"
    )

    // Smooth video-style scrubber state
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }
    val maxIdx = (sweepState.totalCodesets - 1).coerceAtLeast(1)
    LaunchedEffect(sweepState.currentIndex, isScrubbing) {
        if (!isScrubbing) {
            scrubPosition = sweepState.currentIndex.toFloat()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                controller.stop()
                onBack()
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.ink)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (sweepState.isAllCategoriesMode) {
                        "Mega Sweep · ALL IR Devices"
                    } else {
                        "Auto Sweep · ${sweepState.category.displayName}"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (sweepState.triggeredByMcp) {
                        "Jarvis MCP · Scrub back/forward anytime"
                    } else {
                        "${sweepState.totalCodesets} verified codes · Scrub back/forward anytime"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.muted
                )
            }
            IconButton(onClick = {
                controller.stop()
                onBack()
            }) {
                Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = c.danger)
            }
        }

        // Live Pace Selector
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Speed:", style = MaterialTheme.typography.labelSmall, color = c.muted)
            listOf(1000L to "Fast 1.0s", 1500L to "Smooth 1.5s", 2200L to "Calm 2.2s").forEach { (ms, label) ->
                val sel = sweepState.paceMs == ms
                Surface(
                    shape = CircleShape,
                    color = if (sel) c.accent else c.card,
                    modifier = Modifier.clip(CircleShape).clickable { controller.setPace(ms) }
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (sel) Color.White else c.muted,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        when (sweepState.phase) {
            SweepPhase.RUNNING, SweepPhase.PAUSED -> {
                // Main Signal Card + Video-Player Timeline Scrubber
                ColorOsCard(
                    modifier = Modifier.fillMaxWidth(),
                    padding = PaddingValues(20.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .scale(ringScale)
                                    .clip(CircleShape)
                                    .background(
                                        if (sweepState.phase == SweepPhase.RUNNING) c.accentSoft else c.cardAlt
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Radar,
                                    contentDescription = null,
                                    tint = if (sweepState.phase == SweepPhase.RUNNING) c.accent else c.muted,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                if (sweepState.isAllCategoriesMode && cs != null) {
                                    Surface(shape = CircleShape, color = c.accentSoft) {
                                        Text(
                                            text = cs.category.displayName.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.accent,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                }
                                Text(
                                    text = cs?.brand ?: "Preparing...",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = c.ink,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = cs?.variantLabel ?: "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (sweepState.phase == SweepPhase.PAUSED) c.accentSoft else c.cardAlt
                            ) {
                                Text(
                                    text = "${sweepState.currentIndex + 1}/${sweepState.totalCodesets}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (sweepState.phase == SweepPhase.PAUSED) c.accent else c.ink,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // VIDEO-PLAYER STYLE SCRUBBER SLIDER
                        Slider(
                            value = scrubPosition.coerceIn(0f, maxIdx.toFloat()),
                            onValueChange = { next ->
                                isScrubbing = true
                                scrubPosition = next
                                if (sweepState.phase == SweepPhase.RUNNING) {
                                    controller.pause()
                                }
                            },
                            onValueChangeFinished = {
                                isScrubbing = false
                                controller.seekToAndFire(scrubPosition.roundToInt())
                            },
                            valueRange = 0f..maxIdx.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = c.accent,
                                activeTrackColor = c.accent,
                                inactiveTrackColor = c.cardAlt
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = cs?.protocolLabel ?: "IR",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.muted
                            )
                            Text(
                                text = if (sweepState.phase == SweepPhase.PAUSED) {
                                    "PAUSED · Signal #${sweepState.currentIndex + 1}"
                                } else {
                                    "PLAYING · Signal #${sweepState.currentIndex + 1}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sweepState.phase == SweepPhase.PAUSED) c.accent else c.muted,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        // VIDEO-PLAYER TRANSPORT BAR: -5 | Prev | Play/Pause | Replay | Next | +5
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TransportPill(
                                label = "-5",
                                icon = Icons.Rounded.FastRewind,
                                onClick = { controller.stepByAndFire(-5) }
                            )
                            TransportPill(
                                label = "Prev",
                                icon = Icons.Rounded.SkipPrevious,
                                onClick = { controller.stepBackAndFire() }
                            )
                            // Center Play/Pause Circle
                            Surface(
                                shape = CircleShape,
                                color = c.accent,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (sweepState.phase == SweepPhase.PAUSED) controller.resume()
                                        else controller.pause()
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (sweepState.phase == SweepPhase.PAUSED) {
                                            Icons.Rounded.PlayArrow
                                        } else {
                                            Icons.Rounded.Pause
                                        },
                                        contentDescription = "Play/Pause",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            TransportPill(
                                label = "Replay",
                                icon = Icons.Rounded.Refresh,
                                highlighted = true,
                                onClick = { controller.replayCurrent() }
                            )
                            TransportPill(
                                label = "Next",
                                icon = Icons.Rounded.SkipNext,
                                onClick = { controller.stepForwardAndFire() }
                            )
                            TransportPill(
                                label = "+5",
                                icon = Icons.Rounded.FastForward,
                                onClick = { controller.stepByAndFire(+5) }
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        // INLINE VERIFY BUTTONS (Confirm Vol+/Mute/Speed right here without leaving!)
                        Text(
                            text = "Test keys on #${sweepState.currentIndex + 1} (${cs?.brand ?: ""}) to be 100% sure:",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.muted,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            sweepState.activeCategory.verifyButtons.forEach { key ->
                                RepeatableIrSurface(
                                    onTrigger = {
                                        controller.pause()
                                        controller.fireVerifyButton(key)
                                    },
                                    modifier = Modifier.weight(1f).height(46.dp),
                                    containerColor = c.cardAlt,
                                    pressedColor = c.accentSoft,
                                    borderColor = c.border
                                ) {
                                    Text(
                                        text = key.replace("_", " "),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = c.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // RECENTLY FIRED HISTORY STRIP (Never start from the beginning!)
                if (sweepState.recentHistory.size > 1) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Just Fired — Tap any signal to jump back & re-test:",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(sweepState.recentHistory, key = { "${it.index}_${it.codesetId}" }) { item ->
                            val isCurrent = item.index == sweepState.currentIndex
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isCurrent) c.accentSoft else c.card,
                                border = BorderStroke(
                                    1.dp,
                                    if (isCurrent) c.accent else c.border
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { controller.seekToAndFire(item.index) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${item.index + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCurrent) c.accent else c.muted
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = item.brand,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = c.ink,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // GIANT 1-TAP INSTANT AUTO-SAVE BUTTON (Saves immediately & unlocks full remote!)
                Button(
                    onClick = {
                        val saved = controller.lockAndSave()
                        if (saved != null) {
                            onLockedAndOpen(saved)
                        }
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.success),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "IT REACTED! · AUTO-SAVE",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Instantly saves ${cs?.brand ?: "remote"} & opens full control",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                // Optional rename/room step before saving
                TextButton(
                    onClick = { controller.markReacted() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Pick room or custom name first →",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.muted
                    )
                }
            }

            SweepPhase.VERIFYING -> {
                val rooms = listOf("Living Room", "Bedroom", "Office", "Studio", "Kitchen")
                var chosenRoom by remember(sweepState.suggestedRoom) {
                    mutableStateOf(sweepState.suggestedRoom.ifBlank { "Living Room" })
                }
                var chosenName by remember(cs?.id, chosenRoom) {
                    mutableStateOf(
                        sweepState.suggestedRemoteName
                            ?: "$chosenRoom ${cs?.brand ?: ""} ${sweepState.activeCategory.shortName}".trim()
                    )
                }

                ColorOsCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = c.successSoft,
                    borderColor = c.success.copy(alpha = 0.4f)
                ) {
                    Text(
                        text = "Matched: ${cs?.brand ?: ""}",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${sweepState.activeCategory.displayName} · ${cs?.variantLabel ?: ""} (${cs?.protocolLabel ?: ""})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Tap keys to confirm before saving:",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.ink
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        sweepState.activeCategory.verifyButtons.forEach { key ->
                            RepeatableIrSurface(
                                onTrigger = { controller.fireVerifyButton(key) },
                                modifier = Modifier.weight(1f).height(56.dp),
                                containerColor = c.card,
                                pressedColor = c.accentSoft,
                                borderColor = c.border
                            ) {
                                Text(
                                    text = key.replace("_", " "),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.accent
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                ColorOsCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Name & Room", style = MaterialTheme.typography.labelLarge, color = c.muted)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(rooms) { r ->
                            val sel = r == chosenRoom
                            Surface(
                                shape = CircleShape,
                                color = if (sel) c.ink else c.cardAlt,
                                modifier = Modifier.clip(CircleShape).clickable {
                                    chosenRoom = r
                                    chosenName = "$r ${cs?.brand ?: ""} ${sweepState.activeCategory.shortName}".trim()
                                }
                            ) {
                                Text(
                                    text = r,
                                    color = if (sel) c.canvas else c.muted,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = chosenName,
                        onValueChange = { chosenName = it },
                        label = { Text("Remote Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = {
                        val saved = controller.lockAndSave(chosenName, chosenRoom)
                        if (saved != null) {
                            onLockedAndOpen(saved)
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent),
                    modifier = Modifier.fillMaxWidth().height(58.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save & Unlock Full Remote", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { controller.stepBackAndFire() },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("◀ Prev Signal")
                    }
                    OutlinedButton(
                        onClick = { controller.stepForwardAndFire() },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Next Signal ▶")
                    }
                }
            }

            SweepPhase.LOCKED -> {
                val saved = sweepState.lockedRemote
                ColorOsCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = c.successSoft,
                    borderColor = c.success.copy(alpha = 0.4f)
                ) {
                    Text("Auto-Saved!", style = MaterialTheme.typography.headlineMedium, color = c.ink)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${saved?.name ?: "Remote"} (${saved?.brand ?: ""}) is saved and synced to Jarvis MCP.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = c.muted
                    )
                    Spacer(Modifier.height(16.dp))
                    if (saved != null) {
                        Button(
                            onClick = { onLockedAndOpen(saved) },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent),
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Text("Open Full Remote", fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    }
                }
            }

            else -> {
                ColorOsCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = sweepState.lastError ?: "Sweep stopped.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = c.ink
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onBack, shape = RoundedCornerShape(14.dp)) {
                        Text("Return")
                    }
                }
            }
        }
    }
}

@Composable
private fun TransportPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val c = LocalColorOs.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) c.accentSoft else c.cardAlt,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) c.accent else c.ink,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (highlighted) c.accent else c.muted,
                textAlign = TextAlign.Center
            )
        }
    }
}
