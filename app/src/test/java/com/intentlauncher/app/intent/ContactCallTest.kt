package com.intentlauncher.app.intent

import org.junit.Assert.*
import org.junit.Test

class ContactCallTest {
    @Test fun longestNameWinsPerNumberAndShortAliasesStillMatch() {
        val short = Recipient("Alex", "+12025550101")
        val long = short.copy(name = "Alexander Smith")
        val other = short.copy(number = "+12025550102")
        for (rows in listOf(listOf(short, long, other), listOf(other, long, short))) {
            assertEquals(listOf(other, long), RecipientMatches.matching("Alex", rows))
            assertEquals(listOf(long), RecipientMatches.matching("Smith", rows))
        }
    }

    @Test fun arbitraryNamesAndAliases() {
        for ((input, expected) in mapOf(
            "Call Mom" to "Mom", "call   MOM." to "Mom", "Call my best friend" to "Best friend",
            "please call Ananya Patel" to "Ananya patel", "Call Jean-Luc" to "Jean-luc",
            "Could you call André?" to "André", "Call डॉक्टर" to "डॉक्टर",
            "call O’Connor" to "O’connor", "call ravi office" to "Ravi office",
        )) assertEquals(input, expected, ContactCall.alias(input))
    }

    @Test fun ambiguousOrIndirectCommandsNeverDial() {
        for (input in listOf("call", "call 112", "call *123#", "call Mom and Dad", "call mom or dad",
            "do not call mom", "call mom cancel", "call mom later", "call Mom, actually Dad",
            "call mom then open camera", "call mom via whatsapp", "tell me how to call Mom",
            "message Mom saying call Dad", "call +12025550101", "call A\nB", "call Mom;456",
            "call Mom\u200B", "call mom stop", "call never", "call mom instead")) {
            assertNull(input, ContactCall.alias(input))
        }
    }

    @Test fun contactNamesNeverCollideByPrefix() {
        assertNotEquals(ContactCall.alias("Call Alex"), ContactCall.alias("Call Alex work"))
        assertNotEquals(ContactCall.alias("Call Anu"), ContactCall.alias("Call Anuj"))
        assertFalse(ContactCall.handles("Message Alex saying call mom"))
    }
}
