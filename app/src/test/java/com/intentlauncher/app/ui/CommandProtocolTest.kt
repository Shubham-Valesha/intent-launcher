package com.intentlauncher.app.ui

import com.intentlauncher.app.voice.AgentCommand
import com.intentlauncher.app.voice.CommandProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandProtocolTest {
    @Test fun rejectsUntrustedAndCompoundOutput() {
        listOf("shell reboot", "panel android.intent.action.VIEW", "launcher open maps\nvolume 100",
            "volume 101", "rotation 2", "timeout 0", "brightness 0", "volume -1", "launcher ",
            "panel wifi extra", "launcher open \u202eapp", "launcher " + "x".repeat(500)).forEach {
            assertNull(it, CommandProtocol.parse(it))
        }
    }

    @Test fun preservesLauncherText() {
        assertEquals(AgentCommand.Launcher("Open Maps"), CommandProtocol.parse("launcher Open Maps"))
        assertEquals(AgentCommand.Launcher("Call Mom"), CommandProtocol.local("Call Mom"))
    }

    @Test fun supportsBoundedSettings() {
        assertEquals(AgentCommand.Change("volume", 0), CommandProtocol.parse("volume 0"))
        assertEquals(AgentCommand.Change("timeout", 120), CommandProtocol.parse("timeout 120"))
        assertEquals(AgentCommand.Change("brightness", 60), CommandProtocol.local("Set brightness to 60%"))
        assertEquals(AgentCommand.Change("rotation", 1), CommandProtocol.local("Turn on auto rotation"))
        assertEquals(AgentCommand.Panel("wifi"), CommandProtocol.local("Open Wi-Fi settings"))
    }
}
