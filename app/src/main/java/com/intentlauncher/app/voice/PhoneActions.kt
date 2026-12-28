package com.intentlauncher.app.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import kotlin.math.roundToInt

object PhoneActions {
    private val screens = mapOf(
        "wifi" to Settings.ACTION_WIFI_SETTINGS,
        "bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
        "display" to Settings.ACTION_DISPLAY_SETTINGS,
        "sound" to Settings.ACTION_SOUND_SETTINGS,
        "battery" to Settings.ACTION_BATTERY_SAVER_SETTINGS,
        "apps" to Settings.ACTION_APPLICATION_SETTINGS,
        "location" to Settings.ACTION_LOCATION_SOURCE_SETTINGS,
        "privacy" to Settings.ACTION_PRIVACY_SETTINGS,
        "security" to Settings.ACTION_SECURITY_SETTINGS,
        "notifications" to if (android.os.Build.VERSION.SDK_INT >= 33) Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS else Settings.ACTION_SETTINGS,
        "accessibility" to Settings.ACTION_ACCESSIBILITY_SETTINGS,
        "storage" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
        "airplane" to Settings.ACTION_AIRPLANE_MODE_SETTINGS,
        "nfc" to Settings.ACTION_NFC_SETTINGS,
        "date" to Settings.ACTION_DATE_SETTINGS,
        "language" to Settings.ACTION_LOCALE_SETTINGS,
        "keyboard" to Settings.ACTION_INPUT_METHOD_SETTINGS,
        "network" to Settings.ACTION_WIRELESS_SETTINGS,
        "hotspot" to Settings.ACTION_WIRELESS_SETTINGS,
        "vpn" to Settings.ACTION_VPN_SETTINGS,
        "home" to Settings.ACTION_HOME_SETTINGS,
        "system" to Settings.ACTION_SETTINGS,
    )

    fun needsAccess(context: Context, command: AgentCommand) =
        command is AgentCommand.Change && command.setting != "volume" && !Settings.System.canWrite(context)

    fun describe(command: AgentCommand): String = when (command) {
        is AgentCommand.Launcher -> "Run in Intent Launcher\n${command.query}"
        is AgentCommand.Panel -> "Open Android ${command.name} settings for you to make the change."
        is AgentCommand.Change -> when (command.setting) {
            "brightness" -> "Switch to manual brightness and set it to ${command.value}%."
            "volume" -> "Set media volume to ${command.value}%."
            "rotation" -> if (command.value == 1) "Enable auto-rotate." else "Disable auto-rotate."
            "timeout" -> "Set the screen timeout to ${command.value} seconds."
            else -> error("Unsupported setting")
        }
    }

    fun apply(context: Context, command: AgentCommand): String {
        if (command is AgentCommand.Panel) {
            val screen = screens.getValue(command.name)
            context.startActivity(Intent(screen))
            return "Opened Settings. Finish the change there."
        }
        require(command is AgentCommand.Change)
        require(CommandProtocol.parse("${command.setting} ${command.value}") == command)
        if (needsAccess(context, command)) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
            return "Allow Modify system settings, then repeat your request. Nothing changed yet."
        }
        val resolver = context.contentResolver
        fun write(field: String, value: Int): Boolean =
            Settings.System.putInt(resolver, field, value) && Settings.System.getInt(resolver, field, -1) == value
        val ok = when (command.setting) {
            "volume" -> {
                val manager = checkNotNull(context.getSystemService(AudioManager::class.java))
                val stream = AudioManager.STREAM_MUSIC
                val target = (manager.getStreamMaxVolume(stream) * command.value / 100.0).roundToInt()
                check(!manager.isVolumeFixed)
                manager.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
                manager.getStreamVolume(stream) == target
            }
            "brightness" -> {
                val mode = Settings.System.SCREEN_BRIGHTNESS_MODE
                val previous = Settings.System.getInt(resolver, mode)
                if (!write(mode, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)) return "Could not enable manual brightness."
                if (!runCatching { write(Settings.System.SCREEN_BRIGHTNESS, (command.value * 255.0 / 100).roundToInt()) }.getOrDefault(false)) {
                    val restored = runCatching { write(mode, previous) }.getOrDefault(false)
                    return if (restored) "Brightness could not be verified. Restored the previous mode."
                        else "Check display settings. Brightness may still be in manual mode."
                }
                true
            }
            "rotation" -> write(Settings.System.ACCELEROMETER_ROTATION, command.value)
            "timeout" -> write(Settings.System.SCREEN_OFF_TIMEOUT, command.value * 1000)
            else -> false
        }
        return if (ok) "Updated ${command.setting}." else "Android did not confirm the change. Check Settings."
    }
}
