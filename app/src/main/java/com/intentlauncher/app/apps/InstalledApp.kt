package com.intentlauncher.app.apps

import com.intentlauncher.app.intent.TextNormalizer
import java.util.Locale

/**
 * An installed application the user can launch.
 *
 * Kept as plain data so the resolver stays a pure-Kotlin, JVM-testable unit.
 * Icons are never stored here: they are loaded lazily in the UI from the package
 * name, which keeps app discovery cheap and avoids holding drawables in memory.
 */
data class InstalledApp(
    val packageName: String,
    val label: String,
    /** False when the package has no launcher activity the user can open. */
    val hasLaunchIntent: Boolean = true,
) {
    val normalizedLabel: String = TextNormalizer.normalize(label)
    val normalizedPackage: String = packageName.lowercase(Locale.ROOT)

    override fun toString(): String = "$label ($packageName)"
}
