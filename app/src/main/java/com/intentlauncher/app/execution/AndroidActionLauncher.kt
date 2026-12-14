package com.intentlauncher.app.execution

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import com.intentlauncher.app.apps.AppRepository
import com.intentlauncher.app.apps.InstalledApp

/** Real Android implementation of [ActionLauncher]. */
class AndroidActionLauncher(
    context: Context,
    private val appRepository: AppRepository,
) : ActionLauncher {

    private val appContext: Context = context.applicationContext
    private val packageManager = appContext.packageManager

    override fun launchApp(app: InstalledApp): Boolean = appRepository.launch(app)

    override fun openUrl(url: String): Boolean =
        start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    override fun findOnPlayStore(query: String): Boolean {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse(ActionUrls.playStoreApp(query)))
        if (start(market)) return true
        return start(Intent(Intent.ACTION_VIEW, Uri.parse(ActionUrls.playStoreWeb(query))))
    }

    override fun openCamera(): Boolean {
        val candidates = listOf(
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
        )
        for (intent in candidates) {
            val resolvable = runCatching {
                packageManager.resolveActivity(intent, 0) != null
            }.getOrDefault(false)
            if (resolvable && start(intent)) return true
        }
        return false
    }

    private fun start(intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { appContext.startActivity(intent) }.isSuccess
    }
}
