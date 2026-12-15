package com.intentlauncher.app.launcher

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Wraps the Home-role APIs (API 29+) with a safe fallback for devices where the
 * role manager is unavailable. Never throws: the caller always gets an Intent or
 * a boolean it can act on.
 */
class LauncherRoleManager(context: Context) {

    private val appContext: Context = context.applicationContext

    // RoleManager and ROLE_HOME exist on every supported version (minSdk 29).
    private val roleManager: RoleManager? =
        appContext.getSystemService(RoleManager::class.java)

    fun isHomeRoleAvailable(): Boolean =
        runCatching { roleManager?.isRoleAvailable(RoleManager.ROLE_HOME) == true }
            .getOrDefault(false)

    /**
     * True when this app currently owns the Home role.
     *
     * RoleManager is authoritative. The resolveActivity fallback is only used on
     * devices without the role API: on OEM builds it can return a Home candidate
     * even when this app is not the actual default.
     */
    fun isDefaultLauncher(): Boolean {
        val manager = roleManager
        if (isHomeRoleAvailable() && manager != null) {
            return runCatching { manager.isRoleHeld(RoleManager.ROLE_HOME) }
                .getOrDefault(false)
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = runCatching {
            appContext.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull()
        val resolvedPackage = resolved?.activityInfo?.packageName
        return resolvedPackage == appContext.packageName
    }

    /** Intent that asks the user to make Intent Launcher the Home app. */
    fun createRequestHomeRoleIntent(): Intent {
        if (isHomeRoleAvailable()) {
            val request = runCatching {
                roleManager?.createRequestRoleIntent(RoleManager.ROLE_HOME)
            }.getOrNull()
            if (request != null) {
                // No NEW_TASK here: MainActivity starts this through an
                // ActivityResult contract, and NEW_TASK makes Android cancel
                // the result immediately instead of reporting the user's choice.
                return request
            }
        }
        // Fallback is also launched through an ActivityResult contract; clear
        // NEW_TASK so Android delivers the result instead of cancelling it.
        val fallback = homeSettingsIntent()
        fallback.flags = fallback.flags and Intent.FLAG_ACTIVITY_NEW_TASK.inv()
        return fallback
    }

    /** Direct link to the system "Default home app" settings screen. */
    fun homeSettingsIntent(): Intent {
        val intent = Intent(Settings.ACTION_HOME_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val resolvable = runCatching {
            appContext.packageManager.resolveActivity(intent, 0) != null
        }.getOrDefault(false)
        return if (resolvable) {
            intent
        } else {
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
