package com.intentlauncher.app.voice

/** Network output is data. Only these operations can reach the phone. */
sealed interface AgentCommand {
    data class Launcher(val query: String) : AgentCommand
    data class Panel(val name: String) : AgentCommand
    data class Change(val setting: String, val value: Int) : AgentCommand
}

object CommandProtocol {
    val panels = listOf("wifi", "bluetooth", "display", "sound", "battery", "apps", "location",
        "privacy", "security", "notifications", "accessibility", "storage", "airplane", "nfc",
        "date", "language", "keyboard", "network", "hotspot", "vpn", "home", "system")

    fun parse(line: String): AgentCommand? {
        if (line.length !in 1..500 || line.any { it.isISOControl() || it.category == CharCategory.FORMAT }) return null
        val name = line.substringBefore(' ')
        val value = line.substringAfter(' ', "").trim()
        return when (name) {
            "launcher" -> value.takeIf { it.isNotEmpty() }?.let { AgentCommand.Launcher(it) }
            "panel" -> value.takeIf { it in panels }?.let { AgentCommand.Panel(it) }
            "brightness", "volume", "rotation", "timeout" -> {
                if (!value.matches(Regex("[0-9]{1,4}"))) return null
                val number = value.toInt()
                val valid = when (name) {
                    "brightness" -> number in 1..100
                    "volume" -> number in 0..100
                    "rotation" -> number in 0..1
                    else -> number in listOf(15, 30, 60, 120, 300, 600, 1800)
                }
                if (valid) AgentCommand.Change(name, number) else null
            }
            else -> null
        }
    }

    fun local(input: String): AgentCommand {
        val words = input.lowercase().trim().trimEnd('.', '?').replace("wi-fi", "wifi")
            .removePrefix("please ").removePrefix("set ").removePrefix("the ")
            .replace(" to ", " ").removeSuffix("%").removeSuffix(" percent")
            .removeSuffix(" seconds").removePrefix("screen ").removePrefix("media ")
        val panel = words.removePrefix("open ").removeSuffix(" settings")
        if (panel in panels && (words.startsWith("open ") || words.endsWith(" settings"))) {
            return AgentCommand.Panel(panel)
        }
        return when (words) {
            "turn on auto rotation", "auto rotation on" -> AgentCommand.Change("rotation", 1)
            "turn off auto rotation", "auto rotation off" -> AgentCommand.Change("rotation", 0)
            else -> parse(words) as? AgentCommand.Change ?: AgentCommand.Launcher(input)
        }
    }
}
