package com.intentlauncher.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalSuggestionTest {
    @Test fun constrainedSpeechOnlyOverridesCompleteCommands() {
        assertEquals("Open WiFi settings", SpokenSettings.select("open wife i settings", "open wi fi settings"))
        assertEquals("Open YouTube", SpokenSettings.select("open you too", "open you tube"))
        assertEquals("Open WhatsApp", SpokenSettings.select("open what's up", "open whats app"))
        assertEquals("open a document", SpokenSettings.select("open a document", "[unk] open maps"))
        assertEquals("show surat on the map", SpokenSettings.select("show surat on the map", "[unk] on app"))
        // The settings grammar cannot rewrite a message recipient or its channel.
        assertEquals("message mom on what sir", SpokenSettings.select("message mom on what sir", "[unk] whats app"))
        assertEquals("message mom and what's up", SpokenSettings.select("message mom and what's up", "[unk] whats app"))
        assertNull(LocalSuggestion.fallback(SpokenSettings.select("open wifi", "do not open wi fi settings")))
    }

    @Test fun neitherSpeechPassCanDropACancellation() {
        for (negative in listOf("no open wi fi settings", "Don’t open WiFi settings", "never open wifi")) {
            for (text in listOf(SpokenSettings.select(negative, "open wi fi settings"),
                SpokenSettings.select("open wifi settings", negative))) {
                assertNull(LocalSuggestion.validate(text, "open_wifi_settings", emptyMap()))
                assertNull(LocalSuggestion.fallback(text))
            }
        }
    }

    @Test fun rejectedCallsCannotTurnIntoAnUnrequestedSearch() {
        assertNull(LocalSuggestion.validate("Tell me a joke", "show_location_on_map", mapOf("location" to "joke")))
        assertNull(LocalSuggestion.fallback("Tell me a joke"))
        assertNull(LocalSuggestion.validate("Do not open wifi settings", "open_wifi_settings", emptyMap()))
        assertNull(LocalSuggestion.fallback("Do not open wifi settings"))
        assertNull(LocalSuggestion.fallback("Don’t open WiFi settings"))
        assertEquals(AgentCommand.Launcher("Open WhatsApp"), LocalSuggestion.fallback("Open WhatsApp"))
        assertEquals(AgentCommand.Launcher("Search for trains"), LocalSuggestion.fallback("Search for trains"))
    }

    @Test fun spokenSettingsLeaveOtherNumbersAlone() {
        assertEquals("set brightness to 65%", SpokenSettings.normalize("set brightness to sixty five percent"))
        assertEquals("volume 100%", SpokenSettings.normalize("volume one hundred percent"))
        assertEquals("search for thirty percent", SpokenSettings.normalize("search for thirty percent"))
    }

    @Test fun disallowsInventedValuesAndRelativeChanges() {
        val args = mapOf("percent" to 40.0)
        assertEquals(AgentCommand.Change("brightness", 40),
            LocalSuggestion.validate("Set brightness to 40%", "set_brightness", args))
        for (input in listOf("Dim the screen", "Set brightness to 20%", "Dim by 40%",
            "Brightness 40 and volume 50", "Do not set brightness to 40%", "Volume 40%")) {
            assertNull(LocalSuggestion.validate(input, "set_brightness", args))
        }
    }

    @Test fun rejectsUnexpectedToolsOrArguments() {
        assertNull(LocalSuggestion.validate("Open WiFi", "open_wifi_settings", mapOf("extra" to 1)))
        assertNull(LocalSuggestion.validate("Open Maps", "open_app", mapOf("app" to "Mail")))
        assertNull(LocalSuggestion.validate("Open Maps", "send_email", emptyMap()))
        assertNull(LocalSuggestion.validate("Where is Rome", "show_location_on_map", mapOf("location" to "Paris")))
    }
}
