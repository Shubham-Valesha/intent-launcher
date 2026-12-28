package com.intentlauncher.app.action

import com.intentlauncher.app.action.handlers.ComposeMessageHandler
import com.intentlauncher.app.execution.*
import com.intentlauncher.app.intent.*
import org.junit.Assert.*
import org.junit.Test

class MessageActionTest {
    private val mom = Recipient("Mom", "+12025550101")
    private val draft = MessageDraft(mom, Messenger.WHATSAPP, "Tea & coffee? + दूध #1")
    private val parser = IntentParser()
    private fun planned(input: String) = ActionPlanner().plan(parser.parse(input))

    @Test fun messageAndSpokenAliases() {
        for (input in listOf("Message Mom on WhatsApp", "Please message Mom on what's app",
            "Open WhatsApp so I can message Mom", "WhatsApp Mom", "Send a WhatsApp message to Mom",
            "send a message to Mom via whats app", "message Mom on what's up")) {
            assertEquals(input, LauncherIntent.ComposeMessage("Mom", Messenger.WHATSAPP), parser.parse(input))
        }
    }

    @Test fun spokenVoskChannelVariantsKeepRecipientChannelAndDraft() {
        // Synthetic transcripts: the small Vosk English model has no "WhatsApp" token.
        for (input in listOf(
            "message mom on whatsapp",
            "message mom on what's app",
            "message mom on what's up",
            "message mom on what sir",
            "message mom on what surf",
            "message mom on what's that",
            "message mom and what's up",
            "message mom or what's up",
        )) {
            assertEquals(input, LauncherIntent.ComposeMessage("mom", Messenger.WHATSAPP),
                MessageParser.parse(input))
        }
        assertEquals(LauncherIntent.ComposeMessage("mom", Messenger.WHATSAPP, "i am on my way"),
            MessageParser.parse("message mom on what's up saying i am on my way"))
        assertEquals(LauncherIntent.ComposeMessage("mom", Messenger.BUSINESS),
            MessageParser.parse("message mom on what's up business"))
    }

    @Test fun ambiguousSpokenChannelsAreRejectedWithoutGuessingARecipient() {
        // "mom on" can collapse into "moment"; never repair that into a contact.
        val merged = MessageParser.parse("message moment what's up")
        assertNotNull(merged)
        assertTrue(merged!!.recipient.isBlank())
        assertNotEquals(LauncherIntent.ComposeMessage("mom", Messenger.WHATSAPP), merged)
        assertTrue(planned("message moment what's up") is ActionPlanResult.Rejected)
        assertTrue(planned("message mom and SMS") is ActionPlanResult.Rejected)
    }

    @Test fun preservesMessagePunctuationAndAppSelection() {
        assertEquals(LauncherIntent.ComposeMessage("Mom", Messenger.BUSINESS, "Meet at 5:30!"),
            parser.parse("Message Mom on WhatsApp Business: Meet at 5:30!"))
        assertEquals(LauncherIntent.ComposeMessage("Mom", null, "Tea & milk?"),
            parser.parse("Message Mom saying Tea & milk?"))
        assertEquals(LauncherIntent.ComposeMessage("Mom", Messenger.SMS, "I'm late"),
            parser.parse("Text Mom via SMS that I'm late"))
    }

    @Test fun unrelatedRequestsKeepTheirOriginalMeaning() {
        assertEquals(LauncherIntent.OpenApplication("WhatsApp"), parser.parse("Open WhatsApp"))
        assertTrue(parser.parse("Search for message Mom on WhatsApp") is LauncherIntent.WebSearch)
        assertTrue(parser.parse("take a note message Mom on WhatsApp") !is LauncherIntent.ComposeMessage)
        assertNull(MessageParser.parse("WhatsApp Business"))
    }

    @Test fun rejectsMultipleRecipientsMissingTargetsAndUnsupportedChannels() {
        for (input in listOf("message Mom and Dad on WhatsApp", "message Mom or Dad",
            "Message on WhatsApp", "message Mom on Telegram", "do not message Mom on WhatsApp",
            "message Mom on WhatsApp then open Maps", "Message Mom: " + "x".repeat(1001))) {
            assertTrue(input, planned(input) is ActionPlanResult.Rejected)
        }
    }

    @Test fun sameNameAndMultipleNumbersStayDistinct() {
        val other = mom.copy(number = "+12025550102")
        val extra = Recipient("Mom Work", "+12025550103")
        val contacts = listOf(extra, other, mom, mom, Recipient("Mommy", "+12025550104"))
        assertEquals(listOf(mom, other, extra), RecipientMatches.matching("mom", contacts))
        assertTrue(RecipientMatches.matching("Dad", contacts).isEmpty())
        val hindi = Recipient("माँ", "+12025550105")
        assertEquals(listOf(hindi), RecipientMatches.matching("माँ", listOf(hindi)))
    }

    @Test fun rejectsNumberInjectionAndLocalNumbersWithoutCountryCode() {
        assertEquals(mom.number, RecipientMatches.international("+1 (202) 555-0101"))
        for (value in listOf("12345", "2025550101", "+02025550101", "+12025550101?text=hi", "+123;456789")) {
            assertNull(RecipientMatches.international(value))
            assertFalse(mom.copy(number = value).valid)
        }
    }

    @Test fun confirmationRequiresAResolvedRecipientAndOriginalApp() {
        val dispatched = mutableListOf<PlatformRequest>()
        val registry = ActionRegistry(listOf(ComposeMessageHandler(object : PlatformDispatcher {
            override val capabilities = PlatformCapabilities()
            override fun dispatch(request: PlatformRequest): HandoffOutcome {
                dispatched += request
                return HandoffOutcome.Dispatched
            }
        })))
        val plan = (planned("message Mom on WhatsApp") as ActionPlanResult.Planned).plan
        val params = plan.parameters as ActionParameters.ComposeMessage
        assertTrue(registry.execute(plan) is ExecutionResult.NeedsConfirmation)
        assertTrue(registry.executeConfirmed(plan) is ExecutionResult.Failed)
        val resolved = plan.copy(resolution = ResolutionState.RESOLVED, parameters = params.copy(draft = draft))
        val changed = resolved.copy(parameters = params.copy(draft = draft.copy(app = Messenger.SMS)))
        assertTrue(registry.executeConfirmed(changed) is ExecutionResult.Failed)
        assertTrue(registry.execute(resolved) is ExecutionResult.NeedsConfirmation)
        assertTrue(dispatched.isEmpty())
        assertTrue(registry.executeConfirmed(resolved) is ExecutionResult.HandedOff)
        assertEquals(listOf(PlatformRequest.ComposeMessage(draft)), dispatched)
    }

    @Test fun whatsappIsPackageBoundAndTextIsEscaped() {
        fun build(d: MessageDraft) = (PlatformIntentBuilder.build(
            PlatformRequest.ComposeMessage(d), PlatformCapabilities()) as PlatformIntentResult.Built).spec
        val spec = build(draft)
        assertEquals("com.whatsapp", spec.targetPackage)
        assertEquals("https://wa.me/12025550101?text=Tea%20%26%20coffee%3F%20%2B%20%E0%A4%A6%E0%A5%82%E0%A4%A7%20%231", spec.dataUri)
        val business = build(draft.copy(app = Messenger.BUSINESS, body = ""))
        assertEquals("com.whatsapp.w4b", business.targetPackage)
        assertEquals("https://wa.me/12025550101", business.dataUri)
        val sms = build(draft.copy(app = Messenger.SMS))
        assertEquals("android.intent.action.SENDTO", sms.action)
        assertEquals("smsto:+12025550101", sms.dataUri)
        assertEquals(draft.body, sms.extras["sms_body"])
    }
}
