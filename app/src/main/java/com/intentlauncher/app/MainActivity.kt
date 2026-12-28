package com.intentlauncher.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.intentlauncher.app.launcher.LauncherRoleManager
import com.intentlauncher.app.ui.IntentScreen
import com.intentlauncher.app.ui.IntentViewModel
import com.intentlauncher.app.ui.theme.IntentLauncherTheme

/**
 * Single-screen launcher. Declared with ACTION_MAIN + CATEGORY_HOME so the system
 * can offer it as the Home app; the default-role flow uses RoleManager.ROLE_HOME.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: IntentViewModel by viewModels()
    private val launcherRoleManager by lazy { LauncherRoleManager(this) }

    private var isDefaultLauncher by mutableStateOf(false)
    private var roleNotice by mutableStateOf<String?>(null)

    private val homeRoleRequest = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshHomeStatus()
        if (!isDefaultLauncher) {
            roleNotice = "Intent Launcher isn't your Home app yet. You can finish setup in " +
                "Settings → Apps → Default apps → Home app."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        // A Home app must never exit on Back: clear the current question or
        // result instead, and otherwise simply stay on the launcher.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    viewModel.clearTransientState()
                }
            },
        )

        setContent {
            IntentLauncherTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()

                IntentScreen(
                    state = state,
                    isDefaultLauncher = isDefaultLauncher,
                    roleNotice = roleNotice,
                    onQueryChange = viewModel::onQueryChange,
                    onSubmit = viewModel::onSubmit,
                    onSuggestionClick = viewModel::onSuggestionClick,
                    onRecentActionClick = viewModel::onRecentActionClick,
                    onCandidateSelected = viewModel::onCandidateSelected,
                    onNearbyAppClick = viewModel::onNearbyAppClick,
                    onSearchInstead = viewModel::onSearchInstead,
                    onOpenPlayStore = viewModel::onOpenPlayStore,
                    onOpenSettings = viewModel::onOpenSettings,
                    onCloseSettings = viewModel::onCloseSettings,
                    onMemoryToggle = viewModel::onMemoryToggle,
                    onClearRecent = viewModel::onClearRecent,
                    onClearAll = viewModel::onClearAll,
                    onSetDefaultClick = ::requestHomeRole,
                    onOpenHomeSettings = ::openHomeSettings,
                    onDismissRoleNotice = { roleNotice = null },
                    onConfirmMessage = viewModel::onConfirmMessage,
                    onConfirmAction = viewModel::onConfirmAction,
                    onCancelAction = viewModel::onCancelAction,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshHomeStatus()
    }

    /**
     * Fired when the user presses Home while this launcher is already running
     * (singleTask). Each Home press should start with a clean question.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.resetForNewIntent()
        viewModel.refreshApps()
    }

    private fun refreshHomeStatus() {
        val held = launcherRoleManager.isDefaultLauncher()
        isDefaultLauncher = held
        if (held) roleNotice = null
    }

    private fun requestHomeRole() {
        val intent = launcherRoleManager.createRequestHomeRoleIntent()
        val launched = runCatching { homeRoleRequest.launch(intent) }.isSuccess
        if (!launched) {
            roleNotice = "Couldn't open the Home app picker. Open Settings → Apps → " +
                "Default apps → Home app."
        }
    }

    private fun openHomeSettings() {
        val launched = runCatching {
            startActivity(launcherRoleManager.homeSettingsIntent())
        }.isSuccess
        if (!launched) {
            roleNotice = "Open Settings → Apps → Default apps → Home app."
        }
    }
}
