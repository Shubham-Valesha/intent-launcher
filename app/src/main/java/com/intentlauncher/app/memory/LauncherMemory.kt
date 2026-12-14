package com.intentlauncher.app.memory

import com.intentlauncher.app.execution.ActionDestination
import com.intentlauncher.app.execution.ExecutionResult
import kotlinx.coroutines.flow.Flow

/**
 * A remembered destination. Contains no user text: only the destination identity,
 * when it was last reached, and how often.
 */
data class ActionRecord(
    val destination: ActionDestination,
    val lastUsedAt: Long,
    val count: Int,
)

/** Everything local memory knows. [enabled] is false by default (opt-in). */
data class MemoryState(
    val enabled: Boolean = false,
    val records: List<ActionRecord> = emptyList(),
)

/**
 * Optional, private, on-device memory of successful destinations.
 *
 * Implementations must never accept raw user input: [record] only receives an
 * [ActionDestination], so sentences and search queries cannot be stored even by
 * mistake.
 */
interface LauncherMemory {
    val state: Flow<MemoryState>

    suspend fun setEnabled(enabled: Boolean)

    suspend fun record(destination: ActionDestination, timestamp: Long = System.currentTimeMillis())

    /** Forgets recency but keeps aggregate usage frequency. */
    suspend fun clearRecent()

    /** Deletes every stored record. */
    suspend fun clearAll()
}

/**
 * Records a destination only for genuinely successful actions. Selection prompts,
 * misses and failures never become suggestions.
 */
suspend fun LauncherMemory.recordIfSuccessful(
    result: ExecutionResult,
    timestamp: Long = System.currentTimeMillis(),
) {
    val success = result as? ExecutionResult.Success ?: return
    val destination = success.destination ?: return
    record(destination, timestamp)
}
