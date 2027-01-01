package com.jarvis.controlir.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.FilterDrama
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jarvis.controlir.ir.IrCategory
import com.jarvis.controlir.ui.theme.LocalColorOs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun categoryIcon(category: IrCategory): ImageVector = when (category) {
    IrCategory.TV -> Icons.Rounded.Tv
    IrCategory.AC -> Icons.Rounded.AcUnit
    IrCategory.FAN -> Icons.Rounded.Air
    IrCategory.CAMERA -> Icons.Rounded.CameraAlt
    IrCategory.CCTV -> Icons.Rounded.Security
    IrCategory.RECEIVER -> Icons.Rounded.Router
    IrCategory.MEDIA -> Icons.Rounded.SmartDisplay
    IrCategory.DVD -> Icons.Rounded.Album
    IrCategory.PROJECTOR -> Icons.Rounded.Videocam
    IrCategory.AUDIO -> Icons.Rounded.Speaker
    IrCategory.LED -> Icons.Rounded.Lightbulb
    IrCategory.PURIFIER -> Icons.Rounded.FilterDrama
    IrCategory.VACUUM -> Icons.Rounded.CleaningServices
    IrCategory.HEATER -> Icons.Rounded.LocalFireDepartment
    IrCategory.APPLIANCE -> Icons.Rounded.DevicesOther
    IrCategory.RAW -> Icons.Rounded.Tune
}

@Composable
fun categoryAccentColor(category: IrCategory): Color {
    val c = LocalColorOs.current
    return when (category) {
        IrCategory.TV -> c.accent
        IrCategory.AC -> Color(0xFF0EA5E9)
        IrCategory.FAN -> Color(0xFF14B8A6)
        IrCategory.CAMERA -> Color(0xFF8B5CF6)
        IrCategory.CCTV -> Color(0xFFEF4444)
        IrCategory.RECEIVER -> Color(0xFF2563EB)
        IrCategory.MEDIA -> Color(0xFF6366F1)
        IrCategory.DVD -> Color(0xFF7C3AED)
        IrCategory.PROJECTOR -> Color(0xFFF97316)
        IrCategory.AUDIO -> Color(0xFFEC4899)
        IrCategory.LED -> Color(0xFFEAB308)
        IrCategory.PURIFIER -> Color(0xFF06B6D4)
        IrCategory.VACUUM -> Color(0xFF10B981)
        IrCategory.HEATER -> Color(0xFFEA580C)
        IrCategory.APPLIANCE -> Color(0xFF059669)
        IrCategory.RAW -> c.success
    }
}

@Composable
fun ColorOsCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = LocalColorOs.current.card,
    borderColor: Color = LocalColorOs.current.border,
    padding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .clip(shape)
            .let { m -> if (onClick != null) m.clickable(onClick = onClick) else m },
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

/**
 * Tactile ColorOS IR button supporting smooth spring press compression
 * AND continuous press-and-hold auto-repeat (for Volume, Channel, D-Pad, Temp, Brightness).
 */
@Composable
fun RepeatableIrSurface(
    onTrigger: () -> Unit,
    modifier: Modifier = Modifier,
    repeatable: Boolean = false,
    repeatDelayMs: Long = 340L,
    repeatIntervalMs: Long = 135L,
    shape: Shape = RoundedCornerShape(18.dp),
    containerColor: Color = LocalColorOs.current.card,
    pressedColor: Color = LocalColorOs.current.cardAlt,
    borderColor: Color = LocalColorOs.current.border,
    content: @Composable () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val currentTrigger by rememberUpdatedState(onTrigger)
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "ir_btn_scale"
    )
    val bg by animateColorAsState(
        targetValue = if (pressed) pressedColor else containerColor,
        label = "ir_btn_bg"
    )

    Surface(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .pointerInput(repeatable) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        currentTrigger()
                        var repeatJob: kotlinx.coroutines.Job? = null
                        if (repeatable) {
                            coroutineScope {
                                repeatJob = launch {
                                    delay(repeatDelayMs)
                                    while (pressed) {
                                        currentTrigger()
                                        delay(repeatIntervalMs)
                                    }
                                }
                                tryAwaitRelease()
                                pressed = false
                                repeatJob?.cancel()
                            }
                        } else {
                            tryAwaitRelease()
                            pressed = false
                        }
                    }
                )
            },
        shape = shape,
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * Tiny subtle ColorOS IR transmitter LED indicator that pulses smoothly every time
 * the Oppo Reno 16 IR emitter fires a hardware pulse.
 */
@Composable
fun IrPulseIndicator(
    lastPulseAtMs: Long,
    label: String = "IR",
    modifier: Modifier = Modifier
) {
    val c = LocalColorOs.current
    var active by remember { mutableStateOf(false) }
    LaunchedEffect(lastPulseAtMs) {
        if (lastPulseAtMs > 0L) {
            active = true
            delay(200L)
            active = false
        }
    }
    val dotColor by animateColorAsState(
        targetValue = if (active) c.accent else c.muted.copy(alpha = 0.35f),
        label = "ir_dot"
    )
    val dotScale by animateFloatAsState(
        targetValue = if (active) 1.35f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "ir_dot_scale"
    )

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (active) c.accentSoft else c.cardAlt)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .scale(dotScale)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (active) "Sending" else label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) c.accent else c.muted,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    dotColor: Color,
    bgColor: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun IconBadge(
    icon: ImageVector,
    tint: Color,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}
