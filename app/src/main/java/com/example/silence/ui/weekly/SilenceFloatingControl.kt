package com.example.silence.ui.weekly

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.silence.data.AppSettings
import com.example.silence.ui.theme.Ink
import com.example.silence.ui.theme.LeafDark
import com.example.silence.ui.theme.MutedInk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SilenceFloatingControl(
    settings: AppSettings,
    onEnabledChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val ballSize = 56.dp
        val panelWidth = 232.dp
        val panelHeight = 172.dp
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val ballPx = with(density) { ballSize.toPx() }
        val panelWidthPx = with(density) { panelWidth.toPx() }
        val panelHeightPx = with(density) { panelHeight.toPx() }
        val marginPx = with(density) { 16.dp.toPx() }
        val gapPx = with(density) { 8.dp.toPx() }
        val maxX = (widthPx - ballPx - marginPx).coerceAtLeast(0f)
        val maxY = (heightPx - ballPx - marginPx).coerceAtLeast(0f)
        var x by rememberSaveable { mutableStateOf(-1f) }
        var y by rememberSaveable { mutableStateOf(-1f) }
        var expanded by rememberSaveable { mutableStateOf(false) }
        var dragging by remember { mutableStateOf(false) }

        LaunchedEffect(widthPx, heightPx) {
            x = if (x < 0f) maxX else x.coerceIn(marginPx, maxX)
            y = if (y < 0f) (maxY - with(density) { 72.dp.toPx() }).coerceAtLeast(marginPx) else y.coerceIn(marginPx, maxY)
        }
        if (x < 0f || y < 0f) return@BoxWithConstraints

        val ballColor by animateColorAsState(
            targetValue = if (settings.silenceActive) Color(0xFF24557A) else Color(0xFFDDE8CA),
            label = "silenceBallColor"
        )
        val expandRight = x + ballPx / 2f <= widthPx / 2f
        val desiredPanelX = if (expandRight) x + ballPx + gapPx else x - panelWidthPx - gapPx
        val panelX = desiredPanelX.coerceIn(marginPx, (widthPx - panelWidthPx - marginPx).coerceAtLeast(marginPx))
        val panelY = (y + ballPx / 2f - panelHeightPx / 2f)
            .coerceIn(marginPx, (heightPx - panelHeightPx - marginPx).coerceAtLeast(marginPx))

        AnimatedVisibility(
            visible = expanded,
            modifier = Modifier.offset { IntOffset(panelX.roundToInt(), panelY.roundToInt()) },
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut()
        ) {
            Card(
                modifier = Modifier.width(panelWidth),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.97f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            onEnabledChange(!settings.silenceEnabled)
                            expanded = false
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(if (settings.silenceEnabled) "课前静音已开启" else "课前静音已关闭", color = Ink, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (settings.silenceActive) {
                                    val end = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(settings.silenceEndMillis))
                                    "正在静音，预计 $end 恢复"
                                } else "当前未静音",
                                color = if (settings.silenceActive) Color(0xFF24557A) else MutedInk,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = settings.silenceEnabled, onCheckedChange = null)
                    }
                    HorizontalDivider(color = Color(0xFFE8E8E0))
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            expanded = false
                            onOpenSettings()
                        }.padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = LeafDark, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("课前静音设置", modifier = Modifier.weight(1f), color = Ink)
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MutedInk)
                    }
                }
            }
        }

        Box(
            Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .size(ballSize)
                .shadow(if (dragging) 14.dp else 8.dp, CircleShape)
                .clip(CircleShape)
                .background(ballColor)
                .pointerInput(widthPx, heightPx) {
                    detectDragGestures(
                        onDragStart = { dragging = true; expanded = false },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                        onDrag = { change, amount ->
                            change.consume()
                            x = (x + amount.x).coerceIn(marginPx, maxX)
                            y = (y + amount.y).coerceIn(marginPx, maxY)
                        }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { expanded = !expanded },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.NotificationsActive,
                contentDescription = if (settings.silenceActive) "正在课前静音，拖动或点击展开" else "课前静音未启用，拖动或点击展开",
                tint = if (settings.silenceActive) Color.White else LeafDark,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
