package com.mechpuzzle.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mechpuzzle.app.ui.theme.AlchemicalColors

@Composable
fun HomeScreen(
    solvedCount: Int,
    totalPuzzles: Int,
    activeCloudProviderLabel: String,
    onOpenCampaign: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(color = AlchemicalColors.Background, modifier = Modifier.fillMaxSize()) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(28.dp)
        ) {
            Text(
                text = "MECHANICAL PUZZLE",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = AlchemicalColors.BrassBright,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Alchemical Hex-Grid Transmutation Engine",
                style = MaterialTheme.typography.bodyMedium,
                color = AlchemicalColors.MutedText,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(32.dp))

            Surface(
                color = AlchemicalColors.Surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, AlchemicalColors.HexStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(20.dp)
                ) {
                    Text(
                        text = "Campaign Progress",
                        style = MaterialTheme.typography.labelLarge,
                        color = AlchemicalColors.MutedText
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$solvedCount / $totalPuzzles Puzzles Solved",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = AlchemicalColors.Parchment
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Cloud Sync: $activeCloudProviderLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = AlchemicalColors.GlyphTeal
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            Button(
                onClick = onOpenCampaign,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AlchemicalColors.Brass,
                    contentColor = Color(0xFF10151E)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Enter Workshop", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(12.dp))

            OutlinedButton(
                onClick = onOpenSettings,
                border = BorderStroke(1.dp, AlchemicalColors.Brass),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Filled.CloudSync, contentDescription = null, tint = AlchemicalColors.BrassBright)
                Spacer(Modifier.width(8.dp))
                Text("Cloud Sync & Settings", color = AlchemicalColors.Parchment)
            }
        }
    }
}
