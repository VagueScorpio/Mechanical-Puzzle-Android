package com.mechpuzzle.app

import android.app.Application
import com.google.android.gms.games.PlayGamesSdk
import com.mechpuzzle.app.data.local.CampaignAssetLoader
import com.mechpuzzle.app.data.local.LocalProgressRepository
import com.mechpuzzle.app.data.local.MechPuzzleDatabase
import com.mechpuzzle.app.data.sync.SyncManager

class MechPuzzleApplication : Application() {

    val database: MechPuzzleDatabase by lazy { MechPuzzleDatabase.getInstance(this) }
    val campaignLoader: CampaignAssetLoader by lazy { CampaignAssetLoader(this) }
    val repository: LocalProgressRepository by lazy {
        LocalProgressRepository(this, database.dao(), campaignLoader)
    }
    val syncManager: SyncManager by lazy { SyncManager(this, repository) }

    override fun onCreate() {
        super.onCreate()
        // Initialize Play Games Services v2 SDK cleanly (no-ops safely if Play Games app isn't present)
        runCatching { PlayGamesSdk.initialize(this) }
    }
}
