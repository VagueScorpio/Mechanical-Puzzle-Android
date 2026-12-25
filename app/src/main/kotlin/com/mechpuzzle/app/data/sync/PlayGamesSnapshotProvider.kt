package com.mechpuzzle.app.data.sync

import android.app.Activity
import com.google.android.gms.games.PlayGames
import com.google.android.gms.games.SnapshotsClient
import com.google.android.gms.games.snapshot.SnapshotMetadataChange
import com.mechpuzzle.app.data.local.SaveFileSerializer
import com.mechpuzzle.sim.model.SaveFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Google Play Games Services v2 Saved Games provider (`com.google.android.gms:play-services-games-v2`).
 * Strictly uses PGS v2 `PlayGames.getGamesSignInClient` and `PlayGames.getSnapshotsClient`.
 */
class PlayGamesSnapshotProvider : CloudSyncProvider {

    override val kind: CloudProviderKind = CloudProviderKind.PLAY_GAMES_V2

    override suspend fun isSignedIn(activity: Activity?): Boolean {
        val act = activity ?: return false
        return runCatching {
            val authResult = PlayGames.getGamesSignInClient(act).isAuthenticated.await()
            authResult.isAuthenticated
        }.getOrDefault(false)
    }

    override suspend fun signIn(activity: Activity): Result<String> = runCatching {
        val authResult = PlayGames.getGamesSignInClient(activity).signIn().await()
        if (!authResult.isAuthenticated) {
            error("Play Games v2 sign-in was not authenticated. Verify Play Console OAuth configuration.")
        }
        val player = PlayGames.getPlayersClient(activity).currentPlayer.await()
        player.displayName
    }

    override suspend fun downloadSaveFile(activity: Activity?): Result<SaveFile?> = withContext(Dispatchers.IO) {
        runCatching {
            val act = activity ?: error("Activity is required for Play Games v2 snapshot access")
            val snapshotsClient = PlayGames.getSnapshotsClient(act)
            val openResult = snapshotsClient.open(
                SNAPSHOT_NAME,
                /* createIfNotFound = */ true,
                SnapshotsClient.RESOLUTION_POLICY_MOST_RECENTLY_MODIFIED
            ).await()

            val snapshot = openResult.data ?: return@runCatching null
            try {
                val bytes = snapshot.snapshotContents.readFully()
                if (bytes.isEmpty()) {
                    null
                } else {
                    SaveFileSerializer.decodeSaveFile(bytes.toString(Charsets.UTF_8))
                }
            } finally {
                snapshotsClient.discardAndClose(snapshot).await()
            }
        }
    }

    override suspend fun uploadSaveFile(activity: Activity?, saveFile: SaveFile): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val act = activity ?: error("Activity is required for Play Games v2 snapshot upload")
            val snapshotsClient = PlayGames.getSnapshotsClient(act)
            val openResult = snapshotsClient.open(
                SNAPSHOT_NAME,
                /* createIfNotFound = */ true,
                SnapshotsClient.RESOLUTION_POLICY_MOST_RECENTLY_MODIFIED
            ).await()

            val snapshot = openResult.data ?: error("Unable to open Play Games v2 snapshot")
            val payload = SaveFileSerializer.encodeSaveFile(saveFile).toByteArray(Charsets.UTF_8)
            snapshot.snapshotContents.writeBytes(payload)

            val metadataChange = SnapshotMetadataChange.Builder()
                .setDescription("Mechanical Puzzle progress (${saveFile.records.size} solved)")
                .build()

            snapshotsClient.commitAndClose(snapshot, metadataChange).await()
            Unit
        }
    }

    companion object {
        private const val SNAPSHOT_NAME = "mechanical_puzzle_progress_v1"
    }
}
