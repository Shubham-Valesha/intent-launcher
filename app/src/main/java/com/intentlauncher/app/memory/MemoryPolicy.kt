package com.intentlauncher.app.memory

import com.intentlauncher.app.execution.ActionDestination

/**
 * Pure rules for local memory. Every transition is a function of
 * [MemoryState], which makes the privacy and retention behaviour unit-testable
 * without DataStore or a device.
 */
object MemoryPolicy {

    /** Only five distinct destinations are ever retained. */
    const val MAX_RECENT_DESTINATIONS = 5

    /** How many frequent apps the home screen shows. */
    const val MAX_FREQUENT_DESTINATIONS = 3

    /** One successful launch is "recent"; two makes it "frequent". */
    const val FREQUENT_MIN_COUNT = 2

    fun setEnabled(state: MemoryState, enabled: Boolean): MemoryState =
        state.copy(enabled = enabled)

    /**
     * Records a successful destination. Does nothing while memory is disabled.
     * Using the same destination again bumps its count and moves it to the front.
     */
    fun record(
        state: MemoryState,
        destination: ActionDestination,
        timestamp: Long,
    ): MemoryState {
        if (!state.enabled) return state

        val existing = state.records.firstOrNull { sameDestination(it.destination, destination) }
        val updated = existing?.let { record ->
            record.copy(
                destination = destination,
                lastUsedAt = maxOf(timestamp, record.lastUsedAt),
                count = record.count + 1,
            )
        } ?: ActionRecord(destination, timestamp, 1)

        val merged = state.records.filterNot { sameDestination(it.destination, destination) } + updated
        val retained = merged
            .sortedByDescending { it.lastUsedAt }
            .take(MAX_RECENT_DESTINATIONS)

        return state.copy(records = retained)
    }

    /** Most recently reached destinations, newest first. Empty while disabled. */
    fun recent(state: MemoryState, limit: Int = MAX_RECENT_DESTINATIONS): List<ActionRecord> {
        if (!state.enabled) return emptyList()
        return state.records
            .filter { it.lastUsedAt > 0L }
            .sortedByDescending { it.lastUsedAt }
            .take(limit)
    }

    /** Most-used apps (at least [FREQUENT_MIN_COUNT] launches). Empty while disabled. */
    fun frequent(state: MemoryState, limit: Int = MAX_FREQUENT_DESTINATIONS): List<ActionRecord> {
        if (!state.enabled) return emptyList()
        return state.records
            .filter { it.count >= FREQUENT_MIN_COUNT }
            .sortedWith(
                compareByDescending<ActionRecord> { it.count }
                    .thenByDescending { it.lastUsedAt },
            )
            .take(limit)
    }

    /** Removes recency only; aggregate frequency survives. */
    fun clearRecent(state: MemoryState): MemoryState =
        state.copy(records = state.records.map { it.copy(lastUsedAt = 0L) })

    /** Removes every record, but leaves the user's enable/disable choice alone. */
    fun clearAll(state: MemoryState): MemoryState =
        state.copy(records = emptyList())

    private fun sameDestination(a: ActionDestination, b: ActionDestination): Boolean =
        a.kind == b.kind && a.id == b.id
}
