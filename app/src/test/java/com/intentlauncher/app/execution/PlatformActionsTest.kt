package com.intentlauncher.app.execution

import com.intentlauncher.app.memory.LauncherMemory
import com.intentlauncher.app.memory.MemoryState
import com.intentlauncher.app.memory.recordIfSuccessful
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformActionsTest {

    @Test
    fun `timer intent carries length seconds and optional message without skip ui`() {
        val built = PlatformIntentBuilder.build(
            PlatformRequest.SetTimer(900, "Tea"),
            PlatformCapabilities(36),
        ) as PlatformIntentResult.Built

        assertEquals(PlatformIntentBuilder.ACTION_SET_TIMER, built.spec.action)
        assertEquals("android.intent.action.SET_TIMER", built.spec.action)
        assertEquals(900, built.spec.extras[PlatformIntentBuilder.ALARM_EXTRA_LENGTH])
        assertEquals("Tea", built.spec.extras[PlatformIntentBuilder.ALARM_EXTRA_MESSAGE])
        assertFalse(built.spec.extras.containsKey(PlatformIntentBuilder.ALARM_EXTRA_SKIP_UI))
    }

    @Test
    fun `alarm intent carries hour minutes and optional message without skip ui`() {
        val built = PlatformIntentBuilder.build(
            PlatformRequest.SetAlarm(7, 30, "Work"),
            PlatformCapabilities(36),
        ) as PlatformIntentResult.Built

        assertEquals(PlatformIntentBuilder.ACTION_SET_ALARM, built.spec.action)
        assertEquals(7, built.spec.extras[PlatformIntentBuilder.ALARM_EXTRA_HOUR])
        assertEquals(30, built.spec.extras[PlatformIntentBuilder.ALARM_EXTRA_MINUTES])
        assertEquals("Work", built.spec.extras[PlatformIntentBuilder.ALARM_EXTRA_MESSAGE])
        assertFalse(built.spec.extras.containsKey(PlatformIntentBuilder.ALARM_EXTRA_SKIP_UI))
    }

    @Test
    fun `navigation intent uses encoded geo uri and never fabricates coordinates`() {
        val built = PlatformIntentBuilder.build(
            PlatformRequest.OpenNavigation("Café & Bar"),
            PlatformCapabilities(36),
        ) as PlatformIntentResult.Built

        assertEquals(PlatformIntentBuilder.ACTION_VIEW, built.spec.action)
        assertEquals("geo:0,0?q=Caf%C3%A9%20%26%20Bar", built.spec.dataUri)
        assertTrue(built.spec.extras.isEmpty())

        val google = PlatformIntentBuilder.build(
            PlatformRequest.OpenNavigation("Surat", preferGoogleMaps = true),
            PlatformCapabilities(36),
        ) as PlatformIntentResult.Built
        assertEquals("google.navigation:q=Surat", google.spec.dataUri)
    }

    @Test
    fun `note intent uses action send text plain on every supported api level`() {
        val request = PlatformRequest.CreateNote(title = "Groceries", body = "Milk and eggs")

        listOf(29, 31, 33, 34, 36).forEach { apiLevel ->
            val built = PlatformIntentBuilder.build(request, PlatformCapabilities(apiLevel))
            assertTrue(built is PlatformIntentResult.Built)
            val spec = (built as PlatformIntentResult.Built).spec
            assertEquals(PlatformIntentBuilder.ACTION_SEND, spec.action)
            assertEquals(PlatformIntentBuilder.MIME_TEXT_PLAIN, spec.mimeType)
            assertEquals("Groceries", spec.extras[PlatformIntentBuilder.EXTRA_SUBJECT])
            assertEquals("Milk and eggs", spec.extras[PlatformIntentBuilder.EXTRA_TEXT])
            assertFalse(spec.extras.containsKey("android.intent.extra.TITLE"))
        }

        val bodyOnly = PlatformIntentBuilder.build(
            PlatformRequest.CreateNote(title = null, body = "Just text"),
            PlatformCapabilities(36),
        ) as PlatformIntentResult.Built
        assertFalse(bodyOnly.spec.extras.containsKey(PlatformIntentBuilder.EXTRA_SUBJECT))
        assertEquals("Just text", bodyOnly.spec.extras[PlatformIntentBuilder.EXTRA_TEXT])

        val titleOnly = PlatformIntentBuilder.build(
            PlatformRequest.CreateNote(title = "Only title", body = null),
            PlatformCapabilities(36),
        ) as PlatformIntentResult.Built
        assertEquals("Only title", titleOnly.spec.extras[PlatformIntentBuilder.EXTRA_SUBJECT])
        assertEquals("Only title", titleOnly.spec.extras[PlatformIntentBuilder.EXTRA_TEXT])
    }

    @Test
    fun `reminder intent is built only on api 30 plus with optional time`() {
        val request = PlatformRequest.CreateReminder(
            title = "Call Mom",
            text = null,
            timeMillis = 1_700_000_000_000L,
        )

        val api29 = PlatformIntentBuilder.build(request, PlatformCapabilities(29))
        assertTrue(api29 is PlatformIntentResult.Unsupported)
        assertTrue((api29 as PlatformIntentResult.Unsupported).message.contains("Android 11"))

        val api30 = PlatformIntentBuilder.build(request, PlatformCapabilities(30))
            as PlatformIntentResult.Built
        assertEquals(PlatformIntentBuilder.ACTION_CREATE_REMINDER, api30.spec.action)
        assertEquals("Call Mom", api30.spec.extras[PlatformIntentBuilder.EXTRA_TITLE])
        assertEquals(1_700_000_000_000L, api30.spec.extras[PlatformIntentBuilder.EXTRA_TIME])
        assertFalse(api30.spec.extras.containsKey(PlatformIntentBuilder.EXTRA_TEXT))

        val noTime = PlatformIntentBuilder.build(
            PlatformRequest.CreateReminder(title = "Call Mom"),
            PlatformCapabilities(36),
        ) as PlatformIntentResult.Built
        assertFalse(noTime.spec.extras.containsKey(PlatformIntentBuilder.EXTRA_TIME))
    }

    @Test
    fun `urls encode destinations without leaking unescaped query characters`() {
        assertEquals("geo:0,0?q=Caf%C3%A9%20%26%20Bar", ActionUrls.geoMap("Café & Bar"))
        assertEquals(
            "google.navigation:q=Surat%20railway%20station",
            ActionUrls.googleNavigation("Surat railway station"),
        )
    }

    @Test
    fun `handed off results and new payloads are never remembered`() = runBlocking {
        val destinations = mutableListOf<ActionDestination>()
        val memory = object : LauncherMemory {
            override val state = MutableStateFlow(MemoryState(enabled = true))
            override suspend fun setEnabled(enabled: Boolean) = Unit
            override suspend fun record(destination: ActionDestination, timestamp: Long) {
                destinations += destination
            }
            override suspend fun clearRecent() = Unit
            override suspend fun clearAll() = Unit
        }

        memory.recordIfSuccessful(
            ExecutionResult.HandedOff("Opened your clock app with a 15-minute timer."),
            timestamp = 1,
        )
        memory.recordIfSuccessful(
            ExecutionResult.NotSupported("Reminders require Android 11."),
            timestamp = 2,
        )

        assertTrue(destinations.isEmpty())
    }
}
