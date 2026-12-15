package com.intentlauncher.app.memory

import com.intentlauncher.app.calculator.CalculationResult
import com.intentlauncher.app.execution.ActionDestination
import com.intentlauncher.app.execution.ActionKind
import com.intentlauncher.app.execution.ExecutionResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherMemoryTest {

    private class FakeLauncherMemory(initial: MemoryState = MemoryState()) : LauncherMemory {
        private val flow = MutableStateFlow(initial)
        override val state: Flow<MemoryState> = flow

        override suspend fun setEnabled(enabled: Boolean) {
            flow.update { MemoryPolicy.setEnabled(it, enabled) }
        }

        override suspend fun record(destination: ActionDestination, timestamp: Long) {
            flow.update { MemoryPolicy.record(it, destination, timestamp) }
        }

        override suspend fun clearRecent() {
            flow.update { MemoryPolicy.clearRecent(it) }
        }

        override suspend fun clearAll() {
            flow.update { MemoryPolicy.clearAll(it) }
        }

        val current: MemoryState get() = flow.value
    }

    private fun app(packageName: String, label: String) =
        ActionDestination(ActionKind.APP, packageName, label)

    private val youtube = app("com.google.android.youtube", "YouTube")
    private val whatsapp = app("com.whatsapp", "WhatsApp")
    private val maps = app("com.google.android.apps.maps", "Google Maps")
    private val browser = ActionDestination(ActionKind.WEB_SEARCH, "google_search", "Google Search")
    private val camera = ActionDestination(ActionKind.CAMERA, "system_camera", "Camera")

    @Test
    fun `memory is opt-in by default`() {
        assertFalse(MemoryState().enabled)
        assertTrue(MemoryState().records.isEmpty())
    }

    @Test
    fun `disabled memory stores nothing`() = runBlocking {
        val memory = FakeLauncherMemory(MemoryState(enabled = false))
        memory.record(youtube, timestamp = 100)

        assertTrue(memory.current.records.isEmpty())
        assertTrue(MemoryPolicy.recent(memory.current).isEmpty())
        assertTrue(MemoryPolicy.frequent(memory.current).isEmpty())
    }

    @Test
    fun `enabled memory records a successful destination`() = runBlocking {
        val memory = FakeLauncherMemory(MemoryState(enabled = true))
        memory.record(youtube, timestamp = 100)

        val record = memory.current.records.single()
        assertEquals(youtube, record.destination)
        assertEquals(100L, record.lastUsedAt)
        assertEquals(1, record.count)
    }

    @Test
    fun `repeated destination bumps the count and recency`() = runBlocking {
        val memory = FakeLauncherMemory(MemoryState(enabled = true))
        memory.record(youtube, timestamp = 100)
        memory.record(whatsapp, timestamp = 200)
        memory.record(youtube, timestamp = 300)

        assertEquals(2, memory.current.records.size)
        val record = memory.current.records.first { it.destination == youtube }
        assertEquals(2, record.count)
        assertEquals(300L, record.lastUsedAt)
        assertEquals(youtube, MemoryPolicy.recent(memory.current).first().destination)
    }

    @Test
    fun `only five recent destinations are retained`() = runBlocking {
        val memory = FakeLauncherMemory(MemoryState(enabled = true))
        repeat(6) { index ->
            memory.record(app("com.example.app$index", "App $index"), timestamp = index.toLong())
        }

        assertEquals(MemoryPolicy.MAX_RECENT_DESTINATIONS, memory.current.records.size)
        val ids = memory.current.records.map { it.destination.id }
        assertFalse(ids.contains("com.example.app0"))
        assertTrue(ids.contains("com.example.app5"))
    }

    @Test
    fun `frequent apps are ordered by use count`() = runBlocking {
        val memory = FakeLauncherMemory(MemoryState(enabled = true))
        repeat(3) { index -> memory.record(youtube, timestamp = index.toLong()) }
        repeat(2) { index -> memory.record(whatsapp, timestamp = 10L + index) }
        memory.record(maps, timestamp = 20)

        val frequent = MemoryPolicy.frequent(memory.current).map { it.destination }
        assertEquals(listOf(youtube, whatsapp), frequent)
    }

    @Test
    fun `clear recent keeps aggregate frequency`() = runBlocking {
        val memory = FakeLauncherMemory(MemoryState(enabled = true))
        repeat(2) { memory.record(youtube, timestamp = it.toLong()) }
        memory.record(browser, timestamp = 5)
        memory.record(camera, timestamp = 6)

        memory.clearRecent()

        assertTrue(MemoryPolicy.recent(memory.current).isEmpty())
        assertEquals(3, memory.current.records.size)
        assertEquals(
            listOf(youtube),
            MemoryPolicy.frequent(memory.current).map { it.destination },
        )
    }

    @Test
    fun `clear all removes every record but keeps the toggle`() = runBlocking {
        val memory = FakeLauncherMemory(MemoryState(enabled = true))
        memory.record(youtube, timestamp = 1)
        memory.record(browser, timestamp = 2)

        memory.clearAll()

        assertTrue(memory.current.records.isEmpty())
        assertTrue(memory.current.enabled)
        assertTrue(MemoryPolicy.recent(memory.current).isEmpty())
        assertTrue(MemoryPolicy.frequent(memory.current).isEmpty())
    }

    @Test
    fun `disabling hides history without deleting it`() = runBlocking {
        val memory = FakeLauncherMemory(MemoryState(enabled = true))
        memory.record(youtube, timestamp = 1)

        memory.setEnabled(false)
        assertTrue(MemoryPolicy.recent(memory.current).isEmpty())
        assertTrue(MemoryPolicy.frequent(memory.current).isEmpty())
        assertEquals(1, memory.current.records.size)

        memory.setEnabled(true)
        assertEquals(1, MemoryPolicy.recent(memory.current).size)
    }

    @Test
    fun `only successful destinations are remembered`() = runBlocking {
        val memory = FakeLauncherMemory(MemoryState(enabled = true))

        memory.recordIfSuccessful(
            ExecutionResult.Success("Opening YouTube", youtube),
            timestamp = 1,
        )
        assertEquals(1, memory.current.records.size)

        memory.recordIfSuccessful(
            ExecutionResult.NeedsUserSelection("music", emptyList()),
            timestamp = 2,
        )
        memory.recordIfSuccessful(
            ExecutionResult.NotFound("spotify"),
            timestamp = 3,
        )
        memory.recordIfSuccessful(
            ExecutionResult.Failed("Couldn't open it."),
            timestamp = 4,
        )
        memory.recordIfSuccessful(ExecutionResult.UnknownIntention, timestamp = 5)
        memory.recordIfSuccessful(
            ExecutionResult.Success("Looking for it on the Play Store"),
            timestamp = 6,
        )

        assertEquals(1, memory.current.records.size)
    }

    @Test
    fun `calculator results and unsupported actions are never remembered`() = runBlocking {
        val memory = FakeLauncherMemory(MemoryState(enabled = true))

        memory.recordIfSuccessful(
            ExecutionResult.Success(
                message = "Calculated 18% of 5000 = 900",
                destination = null,
                calculation = CalculationResult(
                    expression = "18% of 5,000",
                    headline = "900",
                    copyText = "900",
                ),
            ),
            timestamp = 1,
        )
        memory.recordIfSuccessful(
            ExecutionResult.NotSupported("Unsupported function."),
            timestamp = 2,
        )

        assertTrue(memory.current.records.isEmpty())
    }

    @Test
    fun `stored records never expose raw sentences or search queries`() = runBlocking {
        val memory = FakeLauncherMemory(MemoryState(enabled = true))
        memory.record(youtube, timestamp = 1)
        memory.record(browser, timestamp = 2)

        val encoded = MemoryCodec.encodeAll(memory.current.records).joinToString(" ")
        assertFalse(encoded.contains("YouTube"))
        assertFalse(encoded.contains("Google Search"))
        assertFalse(encoded.contains("write a poem about rain"))
        assertFalse(encoded.contains("com.google.android.youtube"))
    }
}
