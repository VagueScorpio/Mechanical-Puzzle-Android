package com.mechpuzzle.app.data.sync

import android.app.Activity
import com.mechpuzzle.sim.model.SaveFile

enum class CloudProviderKind(val displayName: String, val subtitle: String) {
    OFFLINE(
        displayName = "Offline Only (Local Room)",
        subtitle = "Saves locally on-device with zero network requirements."
    ),
    PLAY_GAMES_V2(
        displayName = "Google Play Games Services v2",
        subtitle = "Automatic Android Saved Games via PGS v2 SnapshotsClient."
    ),
    GOOGLE_DRIVE_APPDATA(
        displayName = "Google Drive AppData",
        subtitle = "Stores hidden progress.json in your private Drive appDataFolder."
    )
}

interface CloudSyncProvider {
    val kind: CloudProviderKind
    suspend fun isSignedIn(activity: Activity?): Boolean
    suspend fun signIn(activity: Activity): Result<String>
    suspend fun downloadSaveFile(activity: Activity?): Result<SaveFile?>
    suspend fun uploadSaveFile(activity: Activity?, saveFile: SaveFile): Result<Unit>
}

class OfflineCloudSyncProvider : CloudSyncProvider {
    override val kind: CloudProviderKind = CloudProviderKind.OFFLINE
    override suspend fun isSignedIn(activity: Activity?): Boolean = true
    override suspend fun signIn(activity: Activity): Result<String> = Result.success("Local Device")
    override suspend fun downloadSaveFile(activity: Activity?): Result<SaveFile?> = Result.success(null)
    override suspend fun uploadSaveFile(activity: Activity?, saveFile: SaveFile): Result<Unit> = Result.success(Unit)
}
