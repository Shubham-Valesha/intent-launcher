package com.intentlauncher.app.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.intentlauncher.app.intent.TextNormalizer
import java.util.Locale

/**
 * Discovers launchable applications and resolves natural-language app requests.
 *
 * [loadLaunchableApps] performs the (relatively expensive) PackageManager query
 * and must be called off the main thread. Resolution and launching afterwards are
 * cheap and safe on the main thread.
 */
class AppRepository(context: Context) {

    private val appContext: Context = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager

    @Volatile
    private var installedApps: List<InstalledApp> = emptyList()

    @Volatile
    private var loaded: Boolean = false

    fun allApps(): List<InstalledApp> = installedApps

    fun isLoaded(): Boolean = loaded

    @Synchronized
    fun loadLaunchableApps(): List<InstalledApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { packageManager.queryIntentActivities(intent, 0) }
            .getOrDefault(emptyList())

        val apps = resolved.asSequence()
            .mapNotNull { info ->
                val activityInfo = info.activityInfo ?: return@mapNotNull null
                val packageName = activityInfo.packageName ?: return@mapNotNull null
                if (packageName == appContext.packageName) return@mapNotNull null
                val label = runCatching { info.loadLabel(packageManager)?.toString() }
                    .getOrNull()
                    ?.trim()
                    .orEmpty()
                    .ifBlank { packageName }
                InstalledApp(packageName = packageName, label = label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
            .toList()

        installedApps = apps
        loaded = true
        return apps
    }

    /** Best installed application for a natural-language target, or null. */
    fun resolve(query: String): InstalledApp? {
        val normalized = TextNormalizer.normalize(query)
        if (normalized.isBlank()) return null
        val terms = (listOf(normalized) + AppAliases.termsFor(normalized)).distinct()

        var best: InstalledApp? = null
        var bestScore = 0
        for (app in installedApps) {
            val score = terms.maxOf { term -> score(app, term) }
            if (score > bestScore) {
                bestScore = score
                best = app
            }
        }
        return if (bestScore >= MIN_SCORE) best else null
    }

    fun isInstalled(packageName: String): Boolean =
        installedApps.any { it.packageName == packageName }

    /** Loose matches used for "did you mean ..." hints. */
    fun searchNearby(query: String, limit: Int = 3): List<InstalledApp> {
        val normalized = TextNormalizer.normalize(query)
        if (normalized.isBlank()) return emptyList()
        val tokens = normalized.split(' ').filter { it.length >= 3 }
        if (tokens.isEmpty()) return emptyList()

        return installedApps.asSequence()
            .map { app -> app to tokens.count { token -> app.normalizedLabel.contains(token) } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
            .toList()
    }

    /** Launches the app's default launcher activity. Returns false on failure. */
    fun launch(app: InstalledApp): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(app.packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching { appContext.startActivity(intent) }.isSuccess
    }

    private fun score(app: InstalledApp, rawTerm: String): Int {
        val term = rawTerm.trim()
        if (term.isBlank()) return 0
        val label = app.normalizedLabel
        val pkg = app.normalizedPackage

        if (pkg == term) return 200
        if (pkg.substringAfterLast('.') == term) return 150
        if (pkg.endsWith(".$term")) return 140
        if (label == term) return 130
        if (label == "$term app") return 120
        if (label.startsWith(term) && term.length >= 3) return 100
        if (term.startsWith(label) && label.length >= 3) return 95
        if (label.contains(term) && term.length >= 4) return 80

        val labelTokens = label.split(' ')
        val termTokens = term.split(' ')
        if (termTokens.size <= 3 &&
            labelTokens.any { labelToken -> labelToken.length >= 4 && labelToken in termTokens }
        ) {
            return 70
        }
        return 0
    }

    private companion object {
        const val MIN_SCORE = 65
    }
}
