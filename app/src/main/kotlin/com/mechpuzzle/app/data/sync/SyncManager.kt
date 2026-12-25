package com.mechpuzzle.app.data.sync

import android.app.Activity
import android.content.Context
import com.mechpuzzle.app.BuildConfig
import com.mechpuzzle.app.data.local.LocalProgressRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SyncStatusState(
    val selectedProvider: CloudProviderKind,
    val isSyncing: Boolean = false,
    val lastSyncMessage: String = "Local saves active",
    val lastSyncEpochMs: Long? = null
)

class SyncManager(
    context: Context,
    private val repository: LocalProgressRepository,
    private val providers: Map<CloudProviderKind, CloudSyncProvider> = mapOf(
        CloudProviderKind.OFFLINE to OfflineCloudSyncProvider(),
        CloudProviderKind.PLAY_GAMES_V2 to PlayGamesSnapshotProvider(),
        CloudProviderKind.GOOGLE_DRIVE_APPDATA to DriveAppDataProvider()
    )
) {
    private val prefs = context.getSharedPreferences("mech_puzzle_sync", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        SyncStatusState(selectedProvider = loadSelectedProvider())
    )
    val state: StateFlow<SyncStatusState> = _state.asStateFlow()

    fun selectProvider(kind: CloudProviderKind) {
        prefs.edit().putString(KEY_PROVIDER, kind.name).apply()
        _state.update {
            it.copy(
                selectedProvider = kind,
                lastSyncMessage = "Switched to ${kind.displayName}"
            )
        }
    }

    suspend fun signInActiveProvider(activity: Activity): Result<String> {
        val provider = providers.getValue(_state.value.selectedProvider)
        val result = provider.signIn(activity)
        _state.update {
            it.copy(
                lastSyncMessage = result.fold(
                    onSuccess = { name -> "Signed in: $name" },
                    onFailure = { err -> err.message ?: "Sign-in failed (offline saves unaffected)" }
                )
            )
        }
        return result
    }

    /**
     * Offline-safe two-way cloud sync:
     * 1. Exports local Room SaveFile.
     * 2. Downloads remote SaveFile (if online & signed in).
     * 3. Merges via SaveFileMerger (union unlocks, best Cost/Cycles/Area, latest solution timestamps).
     * 4. Applies merged result to local Room DB and uploads merged snapshot to cloud.
     */
    suspend fun syncNow(activity: Activity?): Result<Unit> {
        val provider = providers.getValue(_state.value.selectedProvider)
        if (provider.kind == CloudProviderKind.OFFLINE) {
            _state.update { it.copy(lastSyncMessage = "Offline mode — local Room database is up to date.") }
            return Result.success(Unit)
        }

        _state.update { it.copy(isSyncing = true, lastSyncMessage = "Syncing with ${provider.kind.displayName}...") }
        return runCatching {
            val local = repository.exportSaveFile()
            val remote = provider.downloadSaveFile(activity).getOrThrow()
            val merged = SaveFileMerger.merge(local, remote)
            repository.applyMergedSaveFile(merged)
            provider.uploadSaveFile(activity, merged).getOrThrow()
            _state.update {
                it.copy(
                    isSyncing = false,
                    lastSyncEpochMs = System.currentTimeMillis(),
                    lastSyncMessage = "Synced ${merged.records.size} records & ${merged.solutions.size} solutions."
                )
            }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isSyncing = false,
                    lastSyncMessage = "Sync skipped (local data safe): ${err.message}"
                )
            }
        }
    }

    private fun loadSelectedProvider(): CloudProviderKind {
        val saved = prefs.getString(KEY_PROVIDER, BuildConfig.DEFAULT_CLOUD_PROVIDER)
        return CloudProviderKind.entries.firstOrNull { it.name == saved } ?: CloudProviderKind.OFFLINE
    }

    companion object {
        private const val KEY_PROVIDER = "selected_cloud_provider"
    }
}
