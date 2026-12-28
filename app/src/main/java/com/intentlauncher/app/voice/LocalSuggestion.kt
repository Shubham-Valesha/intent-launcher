package com.intentlauncher.app.voice

import com.intentlauncher.app.intent.IntentParser
import com.intentlauncher.app.intent.LauncherIntent

/** Validate parameters against the user's words before displaying a proposal. */
object LocalSuggestion {
    private val explicitSearch = Regex("""^(?:search|google|look up|browse)\b""", RegexOption.IGNORE_CASE)
    private val parser = IntentParser()

    /** A declined model call must not become an implicit browser search or guessed action. */
    fun fallback(input: String): AgentCommand? {
        if (input.isBlank() || SpokenSettings.negated(input)) return null
        val command = CommandProtocol.local(input)
        if (command !is AgentCommand.Launcher) return command
        return when (parser.parse(input)) {
            LauncherIntent.Unknown -> null
            is LauncherIntent.WebSearch -> command.takeIf { explicitSearch.containsMatchIn(input.trim()) }
            else -> command
        }
    }

    fun validate(input: String, name: String, args: Map<String, Any?>): AgentCommand? {
        val words = input.lowercase().replace("wi-fi", "wifi").replace("wi fi", "wifi")
        if (SpokenSettings.negated(words) || Regex("""\b(?:and|then)\b""").containsMatchIn(words)) return null
        fun mentions(pattern: String) = Regex("""\b(?:$pattern)\b""").containsMatchIn(words)
        fun text(field: String): String? {
            val value = (args[field] as? String)?.trim() ?: return null
            return value.takeIf { args.size == 1 && it.isNotBlank() && input.contains(it, ignoreCase = true) &&
                it.none { ch -> ch.isISOControl() || ch.category == CharCategory.FORMAT } }
        }
        return when (name) {
            "open_wifi_settings" -> if (args.isEmpty() && mentions("wifi|wireless")) AgentCommand.Panel("wifi") else null
            "open_bluetooth_settings" -> if (args.isEmpty() && mentions("bluetooth|blue tooth")) AgentCommand.Panel("bluetooth") else null
            "show_location_on_map" -> if (mentions("map|maps|navigate|directions|take me|route|where")) {
                text("location")?.let { AgentCommand.Launcher("Navigate to $it") }
            } else null
            "open_app" -> if (mentions("open|start|launch|run")) {
                text("app")?.let { AgentCommand.Launcher("Open $it") }
            } else null
            "set_brightness", "set_volume" -> {
                val setting = name.removePrefix("set_")
                val cue = if (setting == "brightness") "brightness|bright|dim|screen|display" else "volume|sound|audio"
                if (!mentions(cue) || args.size != 1 || mentions("by")) return null
                val value = args["percent"]?.toString()?.toDoubleOrNull() ?: return null
                val actual = Regex("""-?\d+(?:\.\d+)?""").findAll(words).singleOrNull()?.value?.toDoubleOrNull()
                if (actual != value || value != value.toInt().toDouble()) return null
                CommandProtocol.parse("$setting ${value.toInt()}")
            }
            else -> null
        }
    }
}
