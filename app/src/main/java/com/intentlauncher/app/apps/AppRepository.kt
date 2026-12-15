package com.intentlauncher.app.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Android adapter over [AppResolver]: discovers launchable applications once and
 * resolves requests against that cached list.
 *
 * [loadLaunchableApps] performs the PackageManager queries and must be called off
 * the main thread. Resolution and launching afterwards are cheap.
 */
class AppRepository(context: Context) : AppCatalog {

    private val appContext: Context = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager
    private val resolver = AppResolver()

    @Volatile
    private var installedApps: List<InstalledApp> = emptyList()

    @Volatile
    private var loaded: Boolean = false

    @Volatile
    private var defaultBrowserPackage: String? = null

    @Volatile
    private var browserPackages: List<String> = emptyList()

    /** Cached launch intents, so tapping a suggestion never re-queries the system. */
    private val launchIntents = ConcurrentHashMap<String, Intent>()

    override fun allApps(): List<InstalledApp> = installedApps

    fun isLoaded(): Boolean = loaded

    @Synchronized
    fun loadLaunchableApps(): List<InstalledApp> {
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { packageManager.queryIntentActivities(query, 0) }
            .getOrDefault(emptyList())

        val apps = resolved.asSequence()
            .mapNotNull { info ->
                val activityInfo = info.activityInfo ?: return@mapNotNull null
                val packageName = activityInfo.packageName ?: return@mapNotNull null
                // The launcher never suggests itself.
                if (packageName == appContext.packageName) return@mapNotNull null

                val label = runCatching { info.loadLabel(packageManager)?.toString() }
                    .getOrNull()
                    ?.trim()
                    .orEmpty()
                    .ifBlank { packageName }

                val launchIntent = runCatching {
                    packageManager.getLaunchIntentForPackage(packageName)
                }.getOrNull()
                if (launchIntent != null) {
                    launchIntents[packageName] = launchIntent
                }

                InstalledApp(
                    packageName = packageName,
                    label = label,
                    hasLaunchIntent = launchIntent != null,
                )
            }
            // One entry per package: several launcher activities must not duplicate it.
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
            .toList()

        // Drop cached launch intents for packages that were uninstalled since the
        // last refresh.
        val currentPackages = apps.mapTo(HashSet()) { it.packageName }
        launchIntents.keys.retainAll(currentPackages)

        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
        val handlers = runCatching {
            packageManager.queryIntentActivities(webIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrDefault(emptyList())
            .mapNotNull { it.activityInfo?.packageName }
            .distinct()
        browserPackages = handlers
        val resolvedHandler = runCatching {
            packageManager.resolveActivity(webIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo
                ?.packageName
        }.getOrNull()
        // A resolver/chooser activity is not a browser package; treat it as no
        // explicit default so the resolver can ask the user when needed.
        defaultBrowserPackage = if (handlers.isEmpty()) {
            resolvedHandler
        } else {
            resolvedHandler?.takeIf { it in handlers }
        }

        installedApps = apps
        loaded = true
        return apps
    }

    override fun resolve(query: String): AppResolution =
        resolver.resolve(query, installedApps, defaultBrowserPackage, browserPackages)

    /** Convenience for callers that only care about an immediately launchable app. */
    fun resolveApp(query: String): InstalledApp? = resolve(query).resolvedAppOrNull()

    override fun findApp(packageName: String): InstalledApp? =
        installedApps.firstOrNull { it.packageName == packageName }

    /** Normalized labels plus alias keys for recognising bare app-name phrases. */
    fun knownAppPhrases(): Set<String> = buildSet {
        addAll(AppAliases.knownAliases())
        allApps().forEach { add(it.normalizedLabel) }
    }

    fun isInstalled(packageName: String): Boolean = findApp(packageName) != null

    /** Launches the app's default launcher activity. Returns false on failure. */
    fun launch(app: InstalledApp): Boolean {
        val base = launchIntents[app.packageName]
            ?: runCatching { packageManager.getLaunchIntentForPackage(app.packageName) }
                .getOrNull()
            ?: return false

        val intent = Intent(base)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching { appContext.startActivity(intent) }.isSuccess
    }
}
