package com.intentlauncher.app.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.intentlauncher.app.ui.theme.glass
import java.time.LocalDate

@Composable
internal fun HomeWidgets() {
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    var charge by remember { mutableStateOf<Int?>(if (preview) 78 else null) }
    var charging by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(LocalDate.now()) }

    if (!preview) {
        LifecycleResumeEffect(context) {
            fun updateBattery(intent: Intent) {
                charge = batteryPercent(
                    intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
                    intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1),
                )
                charging = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ==
                    BatteryManager.BATTERY_STATUS_CHARGING
            }

            // Android sends DATE_CHANGED at local midnight. Resuming also catches
            // changes while asleep, without keeping a timer or waking the phone.
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.action == Intent.ACTION_BATTERY_CHANGED) updateBattery(intent)
                    else date = LocalDate.now()
                }
            }
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
                ?.takeIf { it.action == Intent.ACTION_BATTERY_CHANGED }
                ?.let { updateBattery(it) }
            date = LocalDate.now()
            onPauseOrDispose { context.unregisterReceiver(receiver) }
        }
    }

    var entered by remember { mutableStateOf(preview) }
    LaunchedEffect(Unit) { entered = true }
    val reveal = animateFloatAsState(if (entered) 1f else 0f, tween(430), label = "Widget reveal")
    Row(
        Modifier.fillMaxWidth().graphicsLayer {
            alpha = reveal.value
            translationY = (1f - alpha) * 12.dp.toPx()
        },
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val shape = RoundedCornerShape(13)
        val tile = Modifier.weight(1f).aspectRatio(1f)
            .clip(shape)
            .background(Color(0xE210141A))
            .glass(shape, Color.White.copy(alpha = 0.08f))
        BatteryTile(charge, charging, tile)
        YearTile(YearProgress(date), tile)
    }
}

@Composable
private fun YearTile(year: YearProgress, modifier: Modifier) {
    val count = if (year.remaining == 1) " day left" else " days left"
    val elapsed = animateFloatAsState(
        year.elapsed.toFloat(), tween(380), label = "Days elapsed",
    )
    val white = MaterialTheme.colorScheme.onSurface
    BoxWithConstraints(
        modifier.clearAndSetSemantics {
            contentDescription = "${year.remaining}$count in ${year.date.year}, including today"
        },
    ) {
        val inset = maxWidth * 0.06f
        val labelSize = (maxWidth.value * 0.064f).sp
        Column(Modifier.fillMaxSize().padding(start = inset, end = inset, top = inset, bottom = inset * 0.85f)) {
            Canvas(Modifier.fillMaxWidth().weight(1f)) {
                // 19 full rows and a final partial row of four or five dots.
                val dx = size.width / 19
                val dy = size.height / 20
                val radius = minOf(dx, dy) * 0.137f
                val progress = elapsed.value
                repeat(year.days) { day ->
                    val lit = (progress - day).coerceIn(0f, 1f)
                    drawCircle(
                        white.copy(alpha = 0.24f + 0.76f * lit),
                        radius,
                        Offset((day % 19 + 0.5f) * dx, (day / 19 + 0.5f) * dy),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(year.date.year.toString(), color = white, fontWeight = FontWeight.Bold,
                    fontSize = labelSize, lineHeight = labelSize * 1.15f)
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = white, fontWeight = FontWeight.Bold)) {
                            append(year.remaining.toString())
                        }
                        append(count)
                    },
                    color = white.copy(alpha = 0.65f),
                    fontSize = labelSize,
                    lineHeight = labelSize * 1.15f,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun BatteryTile(charge: Int?, charging: Boolean, modifier: Modifier) {
    val value = charge?.let { "$it%" } ?: "—"
    val status = when {
        charge == null -> "Unavailable"
        charge == 100 -> "Fully charged"
        charging -> "Charging"
        else -> "On battery"
    }
    val fill = animateFloatAsState((charge ?: 0) / 100f, tween(550), label = "Battery level")
    val white = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val muted = white.copy(alpha = 0.68f)
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = "Battery, $value, $status" }) {
        val inset = maxWidth * 0.095f
        val labelSize = (maxWidth.value * 0.062f).sp
        val valueSize = (maxWidth.value * 0.115f).sp
        Column(
            Modifier.fillMaxSize().padding(horizontal = inset, vertical = inset * 0.9f),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("BATTERY", color = muted, fontSize = labelSize, letterSpacing = 1.sp,
                    lineHeight = labelSize * 1.2f, maxLines = 1, modifier = Modifier.weight(1f))
                Text(
                    value,
                    color = white,
                    fontWeight = FontWeight.Bold,
                    fontSize = valueSize,
                    lineHeight = valueSize * 1.2f,
                    maxLines = 1,
                    modifier = Modifier.background(white.copy(alpha = 0.06f), RoundedCornerShape(32))
                        .padding(horizontal = inset * 0.5f, vertical = inset * 0.38f),
                )
            }
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("0%", "50%", "100%").forEach {
                        Text(it, color = muted, fontSize = labelSize, lineHeight = labelSize * 1.2f)
                    }
                }
                Spacer(Modifier.height(inset * 0.5f))
                Canvas(Modifier.fillMaxWidth().aspectRatio(5.25f)) {
                    val width = size.width * 0.92f
                    val height = size.height
                    val corner = CornerRadius(height * 0.22f)
                    drawRoundRect(white.copy(alpha = 0.24f), size = Size(width, height), cornerRadius = corner)
                    drawRoundRect(accent, size = Size(width * fill.value, height), cornerRadius = corner)
                    for (i in 1..3) {
                        val x = width * i / 4
                        drawLine(Color.Black.copy(alpha = 0.34f), Offset(x, height * 0.16f),
                            Offset(x, height * 0.84f), strokeWidth = 1.dp.toPx())
                    }
                    drawRoundRect(accent, Offset(size.width * 0.94f, height * 0.18f),
                        Size(size.width * 0.06f, height * 0.64f), CornerRadius(height * 0.08f))
                }
            }
            Text(status, fontSize = labelSize, color = muted, lineHeight = labelSize * 1.2f)
        }
    }
}
