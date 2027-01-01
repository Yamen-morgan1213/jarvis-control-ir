package com.jarvis.controlir.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jarvis.controlir.ir.CustomRawButton
import com.jarvis.controlir.ir.IrCarrierRangeInfo
import com.jarvis.controlir.ir.IrProtocols
import com.jarvis.controlir.ir.IrSignal
import com.jarvis.controlir.ui.components.ColorOsCard
import com.jarvis.controlir.ui.components.IrPulseIndicator
import com.jarvis.controlir.ui.theme.LocalColorOs
import kotlinx.coroutines.launch

@Composable
fun RawIrLabScreen(
    hasIrEmitter: Boolean,
    carrierRanges: List<IrCarrierRangeInfo>,
    lastPulseAtMs: Long,
    initialRemoteName: String = "Custom IR Lab",
    onBack: () -> Unit,
    onTransmitSignal: suspend (IrSignal) -> Result<String>,
    onSaveCustomButton: (remoteName: String, room: String, button: CustomRawButton) -> Unit
) {
    val c = LocalColorOs.current
    val scope = rememberCoroutineScope()

    var mode by remember { mutableIntStateOf(0) } // 0 = Raw Hz + Pattern, 1 = Pronto Hex, 2 = Protocol Forge
    var carrierHzText by remember { mutableStateOf("38000") }
    var patternText by remember { mutableStateOf("9000, 4500, 562, 562, 562, 1687, 562, 562, 562, 40000") }
    var prontoText by remember {
        mutableStateOf("0000 006D 0000 0002 0013 011F 0013 0180")
    }
    var forgeProtocol by remember { mutableStateOf("nec") }
    var forgeHexOrAddr by remember { mutableStateOf("0x20DF10EF") }
    var forgeCmd by remember { mutableStateOf("0x08") }
    var remoteName by remember { mutableStateOf(initialRemoteName) }
    var roomName by remember { mutableStateOf("Living Room") }
    var buttonLabel by remember { mutableStateOf("CUSTOM_1") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    val parsedSignal = remember(mode, carrierHzText, patternText, prontoText, forgeProtocol, forgeHexOrAddr, forgeCmd) {
        when (mode) {
            0 -> {
                val hz = carrierHzText.trim().toIntOrNull() ?: 38000
                IrProtocols.parseRawPattern(hz, patternText)
            }
            1 -> IrProtocols.decodeProntoHex(prontoText)
            else -> {
                val rawHex = forgeHexOrAddr.trim().removePrefix("0x").removePrefix("0X")
                val asHexLong = if (rawHex.length > 4) rawHex.toLongOrNull(16) else null
                val addr = rawHex.toIntOrNull(16) ?: forgeHexOrAddr.trim().toIntOrNull() ?: 0
                val cmd = forgeCmd.trim().removePrefix("0x").removePrefix("0X").toIntOrNull(16)
                    ?: forgeCmd.trim().toIntOrNull() ?: 0
                IrProtocols.synthesize(
                    protocol = forgeProtocol,
                    address = addr and 0xFF,
                    subAddress = (addr ushr 8) and 0xFF,
                    command = cmd,
                    hexValue = asHexLong
                )
            }
        }
    }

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
            Column(modifier = Modifier.weight(1f)) {
                Text("Raw IR Lab & Forge", style = MaterialTheme.typography.titleLarge, color = c.ink)
                Text("Transmit or save literally any IR signal on Earth", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
            IrPulseIndicator(lastPulseAtMs = lastPulseAtMs)
        }

        // Hardware Carrier Frequency Capabilities Card
        ColorOsCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(14.dp)) {
            val rangeDesc = if (!hasIrEmitter) {
                "No IR emitter hardware detected on this device"
            } else if (carrierRanges.isEmpty()) {
                "IR Emitter Active (default 30–60 kHz)"
            } else {
                "Supported Hardware Carriers: " + carrierRanges.joinToString(", ") {
                    "${it.minHz / 1000.0}–${it.maxHz / 1000.0} kHz"
                }
            }
            Text(rangeDesc, style = MaterialTheme.typography.labelLarge, color = if (hasIrEmitter) c.success else c.warning)
        }

        // Mode Switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.cardAlt)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Raw µs", "Pronto Hex", "Protocol Forge").forEachIndexed { idx, title ->
                val sel = idx == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) c.card else Color.Transparent)
                        .clickable { mode = idx }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(title, style = MaterialTheme.typography.labelSmall, color = if (sel) c.ink else c.muted, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Input Card
        ColorOsCard(modifier = Modifier.fillMaxWidth()) {
            when (mode) {
                0 -> {
                    OutlinedTextField(
                        value = carrierHzText,
                        onValueChange = { carrierHzText = it },
                        label = { Text("Carrier Frequency (Hz)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = patternText,
                        onValueChange = { patternText = it },
                        label = { Text("Alternating Mark/Space Pattern (µs)") },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = c.cardAlt,
                            modifier = Modifier.clip(CircleShape).clickable {
                                carrierHzText = "32768"
                                patternText = "488, 7330, 488, 10000"
                                buttonLabel = "CANON_SHUTTER"
                            }
                        ) {
                            Text("Canon RC-6", style = MaterialTheme.typography.labelSmall, color = c.ink, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                        }
                        Surface(
                            shape = CircleShape,
                            color = c.cardAlt,
                            modifier = Modifier.clip(CircleShape).clickable {
                                val lg = IrProtocols.necMsb32(0x20DF10EF)
                                carrierHzText = lg.carrierHz.toString()
                                patternText = lg.patternUs.joinToString(", ")
                                buttonLabel = "LG_POWER"
                            }
                        ) {
                            Text("LG TV Power", style = MaterialTheme.typography.labelSmall, color = c.ink, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                        }
                    }
                }
                1 -> {
                    OutlinedTextField(
                        value = prontoText,
                        onValueChange = { prontoText = it },
                        label = { Text("Pronto Hex (0000 ...)") },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> {
                    Text("Synthesize any IR protocol bit-frame", style = MaterialTheme.typography.labelLarge, color = c.muted)
                    Spacer(Modifier.height(8.dp))
                    val protos = listOf("nec", "necx", "nec42", "samsung32", "sony12", "sony20", "rc5", "rc5x", "rc6", "rca", "panasonic", "pioneer", "mitsubishi", "jvc", "sharp15", "dish", "canon", "nikon", "roomba", "fan12")
                    protos.chunked(4).forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { p ->
                                val sel = forgeProtocol == p
                                Surface(
                                    shape = CircleShape,
                                    color = if (sel) c.accent else c.cardAlt,
                                    modifier = Modifier.weight(1f).clip(CircleShape).clickable { forgeProtocol = p }
                                ) {
                                    Text(
                                        text = p.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (sel) Color.White else c.ink,
                                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = forgeHexOrAddr,
                            onValueChange = { forgeHexOrAddr = it },
                            label = { Text("Hex32 or Addr") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedTextField(
                            value = forgeCmd,
                            onValueChange = { forgeCmd = it },
                            label = { Text("Cmd Hex") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Live Waveform Preview
            parsedSignal.fold(
                onSuccess = { sig ->
                    Text(
                        text = "${sig.carrierHz} Hz · ${sig.patternUs.size} pulses · ${sig.totalDurationMs} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent
                    )
                    Spacer(Modifier.height(6.dp))
                    IrWaveformPreview(pattern = sig.patternUs, accent = c.accent, bg = c.cardAlt)
                },
                onFailure = { err ->
                    Text(err.message ?: "Invalid signal", style = MaterialTheme.typography.bodyMedium, color = c.danger)
                }
            )

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = {
                    val sig = parsedSignal.getOrNull() ?: return@Button
                    scope.launch {
                        val res = onTransmitSignal(sig)
                        res.fold(
                            onSuccess = { msg ->
                                statusIsError = false
                                statusMsg = msg
                            },
                            onFailure = { err ->
                                statusIsError = true
                                statusMsg = err.message ?: "Transmit failed"
                            }
                        )
                    }
                },
                enabled = parsedSignal.isSuccess,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Test Transmit IR Signal", fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }

        if (statusMsg != null) {
            ColorOsCard(
                containerColor = if (statusIsError) c.dangerSoft else c.successSoft,
                borderColor = if (statusIsError) c.danger.copy(alpha = 0.4f) else c.success.copy(alpha = 0.4f),
                padding = PaddingValues(14.dp)
            ) {
                Text(statusMsg!!, style = MaterialTheme.typography.bodyMedium, color = c.ink)
            }
        }

        // Save as Custom Button Card
        ColorOsCard(modifier = Modifier.fillMaxWidth()) {
            Text("Save as Custom Remote Button", style = MaterialTheme.typography.titleMedium, color = c.ink)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = remoteName,
                onValueChange = { remoteName = it },
                label = { Text("Remote Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = buttonLabel,
                    onValueChange = { buttonLabel = it },
                    label = { Text("Button Key") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = roomName,
                    onValueChange = { roomName = it },
                    label = { Text("Room") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = {
                    val sig = parsedSignal.getOrNull() ?: return@OutlinedButton
                    onSaveCustomButton(
                        remoteName,
                        roomName,
                        CustomRawButton(
                            name = buttonLabel.trim().uppercase().ifBlank { "CUSTOM" },
                            carrierHz = sig.carrierHz,
                            patternUs = sig.patternUs.toList(),
                            prontoHex = if (mode == 1) prontoText.trim() else null
                        )
                    )
                    statusIsError = false
                    statusMsg = "Saved '${buttonLabel.uppercase()}' to '$remoteName' (synced to Gemini MCP!)."
                },
                enabled = parsedSignal.isSuccess,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Save Button to Remote", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun IrWaveformPreview(
    pattern: IntArray,
    accent: Color,
    bg: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        val visible = pattern.take(80)
        val total = visible.sumOf { it.toLong() }.coerceAtLeast(1L).toFloat()
        var x = 0f
        visible.forEachIndexed { idx, dur ->
            val w = (dur / total) * size.width
            val isMark = idx % 2 == 0
            if (isMark) {
                drawRect(
                    color = accent,
                    topLeft = Offset(x, 4f),
                    size = Size(w.coerceAtLeast(1.5f), size.height - 8f)
                )
            }
            x += w
        }
    }
}
