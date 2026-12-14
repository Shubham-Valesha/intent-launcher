package com.intentlauncher.app.apps

import com.intentlauncher.app.intent.TextNormalizer

/** An installed application the user can launch. */
data class InstalledApp(
    val packageName: String,
    val label: String,
) {
    val normalizedLabel: String = TextNormalizer.normalize(label)
    val normalizedPackage: String = packageName.lowercase()

    override fun toString(): String = "$label ($packageName)"
}
