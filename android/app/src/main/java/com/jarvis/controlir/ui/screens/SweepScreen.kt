package com.jarvis.controlir.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
            delay(240L)
            pulseBloom = false
        }
    }
    val ringScale by animateFloatAsState(
        targetValue = if (pulseBloom) 1.18f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sweep_ring"
    )

    val progress = if (sweepState.totalCodesets > 0) {
        ((sweepState.currentIndex + 1).toFloat() / sweepState.totalCodesets.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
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
                    color = c.ink
                )
                Text(
                    text = if (sweepState.triggeredByMcp) "Triggered by Jarvis MCP · Deep Scan ${if (sweepState.deepScanEnabled) "ON" else "OFF"}"
                    else "Egypt/MENA + Deep OEM Scan · ${sweepState.totalCodesets} profiles",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.muted
                )
            }
        }

        // Live Pace Selector
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Pace:", style = MaterialTheme.typography.labelSmall, color = c.muted)
            listOf(700L to "Fast 0.7s", 1100L to "Normal 1.1s", 1800L to "Slow 1.8s").forEach { (ms, label) ->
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
                ColorOsCard(
                    modifier = Modifier.fillMaxWidth(),
                    padding = PaddingValues(24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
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
                                modifier = Modifier.size(44.dp)
                            )
                        }

                        Spacer(Modifier.height(16.dp))

                        if (sweepState.isAllCategoriesMode && cs != null) {
                            Surface(shape = CircleShape, color = c.accentSoft) {
                                Text(
                                    text = cs.category.displayName.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        Text(
                            text = cs?.brand ?: "Preparing...",
                            style = MaterialTheme.typography.displaySmall,
                            color = c.ink,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = cs?.variantLabel ?: "",
                            style = MaterialTheme.typography.bodyLarge,
                            color = c.muted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = CircleShape,
                            color = c.cardAlt
                        ) {
                            Text(
                                text = "${cs?.protocolLabel ?: "IR"}  ·  Pulse ${sweepState.currentIndex + 1} / ${sweepState.totalCodesets}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.ink,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }

                        Spacer(Modifier.height(18.dp))

                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(CircleShape),
                            color = c.accent,
                            trackColor = c.cardAlt
                        )

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (sweepState.phase == SweepPhase.PAUSED) {
                                "Paused — tap IT REACTED! if it responded, or Back 1 Step if you tapped a split-second late."
                            } else {
                                "Point top edge of your Oppo Reno 16 5G at the device and tap IT REACTED! the instant it responds."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.muted,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                // GIANT, UNMISTAKABLE "IT REACTED!" BUTTON
                Button(
                    onClick = { controller.markReacted() },
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.success),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "IT REACTED!",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Secondary controls: Back 1 Step + Pause/Resume + Stop
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { controller.stepBackAndFire() },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Back 1", fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = {
                            if (sweepState.phase == SweepPhase.PAUSED) controller.resume()
                            else controller.pause()
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) {
                        Icon(
                            if (sweepState.phase == SweepPhase.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (sweepState.phase == SweepPhase.PAUSED) "Resume" else "Pause",
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            controller.stop()
                            onBack()
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = c.danger)
                    }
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
                        text = "Matched Candidate: ${cs?.brand ?: ""}",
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
                        text = "Tap 1–2 extra keys to verify full control:",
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
                                    chosenName = "$r ${cs?.brand ?: ""} ${sweepState.category.shortName}".trim()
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
                    Text("Works! Save & Unlock Full Remote", style = MaterialTheme.typography.titleMedium, color = Color.White)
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
                        Text("Back 1 Step")
                    }
                    OutlinedButton(
                        onClick = { controller.rejectAndContinue() },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Try Next Brand")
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
                    Text("Paired & Saved!", style = MaterialTheme.typography.headlineMedium, color = c.ink)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${saved?.name ?: "Remote"} (${saved?.brand ?: ""}) is locked and synced to Jarvis MCP.",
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
