package com.intentlauncher.app.memory

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.intentlauncher.app.execution.ActionDestination
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.launcherMemoryDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "launcher_memory",
)

/** Creates the single process-wide memory store. */
fun createLauncherMemory(context: Context): LauncherMemory =
    DataStoreLauncherMemory(context.applicationContext.launcherMemoryDataStore)

/**
 * DataStore-backed local memory. Everything lives in one preferences file; no
 * network, no analytics, no backup (the app disables backup entirely).
 */
class DataStoreLauncherMemory(
    private val dataStore: DataStore<Preferences>,
) : LauncherMemory {

    override val state: Flow<MemoryState> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences -> preferences.toMemoryState() }

    override suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[ENABLED] = enabled }
    }

    override suspend fun record(destination: ActionDestination, timestamp: Long) {
        dataStore.edit { preferences ->
            val current = preferences.toMemoryState()
            val next = MemoryPolicy.record(current, destination, timestamp)
            if (next != current) {
                preferences[RECORDS] = MemoryCodec.encodeAll(next.records)
            }
        }
    }

    override suspend fun clearRecent() {
        dataStore.edit { preferences ->
            val current = preferences.toMemoryState()
            preferences[RECORDS] = MemoryCodec.encodeAll(MemoryPolicy.clearRecent(current).records)
        }
    }

    override suspend fun clearAll() {
        dataStore.edit { preferences -> preferences.remove(RECORDS) }
    }

    private fun Preferences.toMemoryState(): MemoryState = MemoryState(
        enabled = this[ENABLED] ?: false,
        records = MemoryCodec.decodeAll(this[RECORDS] ?: emptySet()),
    )

    private companion object {
        val ENABLED = booleanPreferencesKey("memory_enabled")
        val RECORDS = stringSetPreferencesKey("memory_records")
    }
}
