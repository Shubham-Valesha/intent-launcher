package com.intentlauncher.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Icons are loaded once per package and reused (128 px keeps them crisp). */
private const val ICON_PIXELS = 128
private val iconCache = ConcurrentHashMap<String, ImageBitmap>()

/**
 * Real installed-app icon, with a monogram fallback when the package (or its
 * icon) is unavailable. Never throws and never blocks the main thread.
 */
@Composable
fun AppIcon(
    packageName: String?,
    label: String,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var icon by remember(packageName) {
        mutableStateOf(packageName?.let { iconCache[it] })
    }

    LaunchedEffect(packageName) {
        val name = packageName ?: return@LaunchedEffect
        if (icon != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager
                    .getApplicationIcon(name)
                    .toBitmap(ICON_PIXELS, ICON_PIXELS)
                    .asImageBitmap()
            }.getOrNull()
        }
        loaded?.let { iconCache[name] = it }
        icon = loaded
    }

    val currentIcon = icon
    if (currentIcon != null) {
        Image(
            bitmap = currentIcon,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size),
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.28f))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.trim().firstOrNull()?.uppercase(Locale.getDefault()) ?: "?",
                fontSize = (size.value * 0.52f).sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
