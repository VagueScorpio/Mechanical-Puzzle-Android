package com.mechpuzzle.app.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mechpuzzle.app.data.sync.CloudProviderKind
import com.mechpuzzle.app.data.sync.SyncManager
import com.mechpuzzle.app.ui.theme.AlchemicalColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    playerId: String,
    syncManager: SyncManager,
    onBack: () -> Unit
) {
    val syncState by syncManager.state.collectAsState()
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as? Activity

    Scaffold(
        containerColor = AlchemicalColors.Background,
        topBar = {
            TopAppBar(
                title = { Text("Cloud Sync & Settings", color = AlchemicalColors.BrassBright, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AlchemicalColors.Parchment)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AlchemicalColors.Surface)
            )
        }
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = "Cloud Save Provider",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = AlchemicalColors.Brass
            )
            Text(
                text = "Local Room storage always remains active offline. Cloud sync uses best-score-merge (minimum Cost/Cycles/Area) + latest solution timestamp.",
                style = MaterialTheme.typography.bodySmall,
                color = AlchemicalColors.MutedText
            )

            for (kind in CloudProviderKind.entries) {
                val selected = syncState.selectedProvider == kind
                Surface(
                    onClick = { syncManager.selectProvider(kind) },
                    shape = RoundedCornerShape(14.dp),
                    color = AlchemicalColors.Surface,
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) AlchemicalColors.Brass else AlchemicalColors.HexStroke
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { syncManager.selectProvider(kind) },
                            colors = RadioButtonDefaults.colors(selectedColor = AlchemicalColors.Brass)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = kind.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = AlchemicalColors.Parchment
                            )
                            Text(
                                text = kind.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = AlchemicalColors.MutedText
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            if (syncState.selectedProvider != CloudProviderKind.OFFLINE) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            if (activity != null) {
                                scope.launch { syncManager.signInActiveProvider(activity) }
                            }
                        },
                        enabled = !syncState.isSyncing,
                        border = BorderStroke(1.dp, AlchemicalColors.Brass),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, tint = AlchemicalColors.BrassBright)
                        Spacer(Modifier.width(6.dp))
                        Text("Sign In", color = AlchemicalColors.Parchment)
                    }

                    Button(
                        onClick = {
                            scope.launch { syncManager.syncNow(activity) }
                        },
                        enabled = !syncState.isSyncing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AlchemicalColors.Brass,
                            contentColor = Color(0xFF10151E)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (syncState.isSyncing) {
                            CircularProgressIndicator(strokeWidth = 2.dp, color = Color(0xFF10151E))
                        } else {
                            Icon(Icons.Filled.CloudSync, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Now", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Surface(
                color = AlchemicalColors.SurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Sync Status", style = MaterialTheme.typography.labelMedium, color = AlchemicalColors.Brass)
                    Spacer(Modifier.height(4.dp))
                    Text(syncState.lastSyncMessage, style = MaterialTheme.typography.bodySmall, color = AlchemicalColors.Parchment)
                    Spacer(Modifier.height(6.dp))
                    Text("Player ID: $playerId", style = MaterialTheme.typography.labelSmall, color = AlchemicalColors.MutedText)
                }
            }
        }
    }
}
