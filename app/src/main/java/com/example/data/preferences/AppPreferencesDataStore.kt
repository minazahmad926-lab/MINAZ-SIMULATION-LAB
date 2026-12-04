package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.minazDataStore: DataStore<Preferences> by preferencesDataStore(name = "minaz_lab_settings")

data class LabAppSettings(
    val welcomeCompleted: Boolean = false,
    val experimentModeName: String = "MODE_B_INFORMED",
    val aiExecutionModeName: String = "HYBRID_ADAPTIVE",
    val selectedCloudModel: String = "gemini-4-hydrogen",
    val offlineModeOnly: Boolean = false,
    val networkPermissionAllowed: Boolean = true,
    val maxSessionRequests: Int = 50,
    val maxOutputTokens: Int = 4096,
    val deterministicSeed: Long = 42019L,
    val tickCadenceMs: Long = 160L,
    val persistMemoriesEnabled: Boolean = true,
    val autoSyncCloudEnabled: Boolean = true,
)

class AppPreferencesDataStore(
    private val context: Context,
) {
    private object Keys {
        val WELCOME_COMPLETED = booleanPreferencesKey("welcome_completed")
        val EXPERIMENT_MODE = stringPreferencesKey("experiment_mode")
        val AI_EXECUTION_MODE = stringPreferencesKey("ai_execution_mode")
        val CLOUD_MODEL = stringPreferencesKey("selected_cloud_model")
        val OFFLINE_MODE_ONLY = booleanPreferencesKey("offline_mode_only")
        val NETWORK_ALLOWED = booleanPreferencesKey("network_permission_allowed")
        val MAX_REQUESTS = intPreferencesKey("max_session_requests")
        val MAX_TOKENS = intPreferencesKey("max_output_tokens")
        val DETERMINISTIC_SEED = longPreferencesKey("deterministic_seed")
        val TICK_CADENCE_MS = longPreferencesKey("tick_cadence_ms")
        val PERSIST_MEMORIES = booleanPreferencesKey("persist_memories_enabled")
        val AUTO_SYNC_CLOUD = booleanPreferencesKey("auto_sync_cloud_enabled")
    }

    val settings: Flow<LabAppSettings> = context.applicationContext.minazDataStore.data.map { prefs ->
        LabAppSettings(
            welcomeCompleted = prefs[Keys.WELCOME_COMPLETED] ?: false,
            experimentModeName = prefs[Keys.EXPERIMENT_MODE] ?: "MODE_B_INFORMED",
            aiExecutionModeName = prefs[Keys.AI_EXECUTION_MODE] ?: "HYBRID_ADAPTIVE",
            selectedCloudModel = prefs[Keys.CLOUD_MODEL] ?: "gemini-4-hydrogen",
            offlineModeOnly = prefs[Keys.OFFLINE_MODE_ONLY] ?: false,
            networkPermissionAllowed = prefs[Keys.NETWORK_ALLOWED] ?: true,
            maxSessionRequests = (prefs[Keys.MAX_REQUESTS] ?: 50).coerceIn(1, 500),
            maxOutputTokens = (prefs[Keys.MAX_TOKENS] ?: 4096).coerceIn(256, 8192),
            deterministicSeed = prefs[Keys.DETERMINISTIC_SEED] ?: 42019L,
            tickCadenceMs = (prefs[Keys.TICK_CADENCE_MS] ?: 160L).coerceIn(100L, 2000L),
            persistMemoriesEnabled = prefs[Keys.PERSIST_MEMORIES] ?: true,
            autoSyncCloudEnabled = prefs[Keys.AUTO_SYNC_CLOUD] ?: true,
        )
    }

    suspend fun setWelcomeCompleted(completed: Boolean) {
        context.applicationContext.minazDataStore.edit { it[Keys.WELCOME_COMPLETED] = completed }
    }

    suspend fun setExperimentMode(modeName: String) {
        context.applicationContext.minazDataStore.edit { it[Keys.EXPERIMENT_MODE] = modeName }
    }

    suspend fun setAiExecutionMode(modeName: String) {
        context.applicationContext.minazDataStore.edit { it[Keys.AI_EXECUTION_MODE] = modeName }
    }

    suspend fun updateAiProviderConfig(
        selectedCloudModel: String,
        offlineModeOnly: Boolean,
        networkAllowed: Boolean,
        maxSessionRequests: Int,
        maxOutputTokens: Int,
    ) {
        context.applicationContext.minazDataStore.edit {
            it[Keys.CLOUD_MODEL] = selectedCloudModel
            it[Keys.OFFLINE_MODE_ONLY] = offlineModeOnly
            it[Keys.NETWORK_ALLOWED] = networkAllowed
            it[Keys.MAX_REQUESTS] = maxSessionRequests.coerceIn(1, 500)
            it[Keys.MAX_TOKENS] = maxOutputTokens.coerceIn(256, 8192)
        }
    }

    suspend fun updateAppSettings(
        deterministicSeed: Long,
        tickCadenceMs: Long,
        persistMemoriesEnabled: Boolean,
        autoSyncCloudEnabled: Boolean,
    ) {
        context.applicationContext.minazDataStore.edit {
            it[Keys.DETERMINISTIC_SEED] = deterministicSeed
            it[Keys.TICK_CADENCE_MS] = tickCadenceMs.coerceIn(100L, 2000L)
            it[Keys.PERSIST_MEMORIES] = persistMemoriesEnabled
            it[Keys.AUTO_SYNC_CLOUD] = autoSyncCloudEnabled
        }
    }
}
