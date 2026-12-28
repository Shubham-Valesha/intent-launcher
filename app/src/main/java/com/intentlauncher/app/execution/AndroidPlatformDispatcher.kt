package com.intentlauncher.app.execution

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

/**
 * Executes typed everyday hand-offs against Android intents.
 *
 * Kept behind an interface so handlers are injectable/testable and so
 * instrumentation tests can avoid launching third-party apps.
 */
interface PlatformDispatcher {
    val capabilities: PlatformCapabilities
    fun dispatch(request: PlatformRequest): HandoffOutcome
}

/** Default dispatcher used when a caller only exercises legacy capabilities. */
object UnavailablePlatformDispatcher : PlatformDispatcher {
    override val capabilities: PlatformCapabilities = PlatformCapabilities(Int.MAX_VALUE)

    override fun dispatch(request: PlatformRequest): HandoffOutcome =
        HandoffOutcome.Unsupported("That hand-off isn't available in this environment.")
}

/**
 * Real Android implementation of [PlatformDispatcher].
 *
 * Resolution happens before startActivity so "no handler" is reported honestly.
 * Multiple handlers get the system chooser; no package (Google Maps included) is
 * ever forced unless the user explicitly asked for it via the Google-specific URI.
 */
class AndroidPlatformDispatcher(
    context: Context,
    override val capabilities: PlatformCapabilities = PlatformCapabilities(Build.VERSION.SDK_INT),
) : PlatformDispatcher {

    private val appContext: Context = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager

    override fun dispatch(request: PlatformRequest): HandoffOutcome {
        val spec = when (val built = PlatformIntentBuilder.build(request, capabilities)) {
            is PlatformIntentResult.Unsupported -> return HandoffOutcome.Unsupported(built.message)
            is PlatformIntentResult.Built -> built.spec
        }

        val baseIntent = try {
            toAndroidIntent(request, spec)
        } catch (e: SecurityException) {
            return HandoffOutcome.SecurityDenied(
                "Android denied permission to open an app for this action.",
            )
        }

        baseIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val handlers = try {
            packageManager.queryIntentActivities(baseIntent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (e: RuntimeException) {
            emptyList()
        }

        if (handlers.isEmpty()) {
            return HandoffOutcome.NoHandler("No app is available for this action.")
        }

        val launchIntent = if (handlers.size > 1) {
            Intent.createChooser(baseIntent, null).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            baseIntent
        }

        return try {
            appContext.startActivity(launchIntent)
            HandoffOutcome.Dispatched
        } catch (e: ActivityNotFoundException) {
            HandoffOutcome.NoHandler("No app is available for this action.")
        } catch (e: SecurityException) {
            HandoffOutcome.SecurityDenied(
                "Android denied permission to open an app for this action.",
            )
        } catch (e: RuntimeException) {
            HandoffOutcome.Failed("Couldn't open an app for this action.")
        }
    }

    private fun toAndroidIntent(request: PlatformRequest, spec: IntentSpec): Intent {
        val intent = when {
            request is PlatformRequest.OpenNavigation && !request.preferGoogleMaps -> Intent(
                spec.action,
                Uri.Builder()
                    .scheme("geo")
                    .opaquePart("0,0")
                    .appendQueryParameter("q", request.destination)
                    .build(),
            )

            request is PlatformRequest.OpenNavigation -> Intent(
                spec.action,
                Uri.parse(ActionUrls.googleNavigation(request.destination)),
            )

            spec.dataUri != null -> Intent(spec.action, Uri.parse(spec.dataUri))
            else -> Intent(spec.action)
        }

        spec.targetPackage?.let { intent.setPackage(it) }
        spec.mimeType?.let { intent.type = it }
        for ((key, value) in spec.extras) {
            when (value) {
                is Int -> intent.putExtra(key, value)
                is Long -> intent.putExtra(key, value)
                is Boolean -> intent.putExtra(key, value)
                is String -> intent.putExtra(key, value)
            }
        }
        return intent
    }
}
