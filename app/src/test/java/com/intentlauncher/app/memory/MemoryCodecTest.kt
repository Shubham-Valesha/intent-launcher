package com.intentlauncher.app.memory

import com.intentlauncher.app.execution.ActionDestination
import com.intentlauncher.app.execution.ActionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryCodecTest {

    private val youtube = ActionRecord(
        destination = ActionDestination(ActionKind.APP, "com.google.android.youtube", "YouTube"),
        lastUsedAt = 1_700_000_000_000L,
        count = 4,
    )

    @Test
    fun `records survive a round trip`() {
        val restored = MemoryCodec.decode(MemoryCodec.encode(youtube))
        assertEquals(youtube, restored)
    }

    @Test
    fun `labels with separators and unicode survive`() {
        val tricky = ActionRecord(
            destination = ActionDestination(
                ActionKind.WEB_SEARCH,
                "google_search",
                "Café | Music & Co ✓",
            ),
            lastUsedAt = 42,
            count = 2,
        )
        assertEquals(tricky, MemoryCodec.decode(MemoryCodec.encode(tricky)))
    }

    @Test
    fun `malformed values are ignored`() {
        assertNull(MemoryCodec.decode(""))
        assertNull(MemoryCodec.decode("garbage"))
        assertNull(MemoryCodec.decode("v1|APP"))
        assertNull(MemoryCodec.decode("v2|APP|a|b|1|1"))
        assertNull(MemoryCodec.decode("v1|NOT_A_KIND|a|b|1|1"))
        assertNull(MemoryCodec.decode("v1|APP|a|b|nope|1"))
        assertNull(MemoryCodec.decode("v1|APP|a|b|1|0"))
        assertNull(MemoryCodec.decode("v1|APP|*|b|1|1"))
    }

    @Test
    fun `decode all drops invalid entries and sorts by recency`() {
        val older = youtube.copy(lastUsedAt = 10)
        val newer = youtube.copy(lastUsedAt = 20, count = 1)
        val decoded = MemoryCodec.decodeAll(
            setOf(MemoryCodec.encode(older), MemoryCodec.encode(newer), "broken"),
        )

        assertEquals(listOf(newer, older), decoded)
    }

    @Test
    fun `encoded values are opaque`() {
        val encoded = MemoryCodec.encode(youtube)
        assertFalse(encoded.contains("YouTube"))
        assertFalse(encoded.contains("com.google.android.youtube"))
        assertTrue(encoded.startsWith("v1|APP|"))
    }
}
