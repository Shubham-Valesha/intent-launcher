package com.intentlauncher.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Soft pools of light behind the glass, cached until the window changes size. */
fun Modifier.slateBackground() = drawWithCache {
    val base = Brush.verticalGradient(listOf(BackgroundTop, BackgroundMid, BackgroundBottom))
    val glow = Brush.radialGradient(
        listOf(Color(0x907DA1B9), Color.Transparent),
        Offset(size.width * 0.04f, size.height * 0.12f), size.width * 0.88f,
    )
    val edge = Brush.radialGradient(
        listOf(Color(0x804978A7), Color.Transparent),
        Offset(size.width * 1.12f, size.height * 0.54f), size.width * 0.85f,
    )
    onDrawBehind {
        drawRect(base)
        drawRect(glow)
        drawRect(edge)
    }
}

fun Modifier.glass(shape: Shape, tint: Color = Stroke) = clip(shape)
    .background(
        Brush.linearGradient(
            listOf(Color(0x20FFFFFF), Color(0x070F2139), Color(0x13D6E8FF)),
        ),
    )
    .border(
        1.dp,
        Brush.linearGradient(listOf(Mist.copy(alpha = 0.62f), tint, Accent.copy(alpha = 0.32f))),
        shape,
    )
