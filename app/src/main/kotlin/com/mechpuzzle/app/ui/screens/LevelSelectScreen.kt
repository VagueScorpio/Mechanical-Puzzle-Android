package com.mechpuzzle.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mechpuzzle.app.ui.theme.AlchemicalColors
import com.mechpuzzle.sim.model.PuzzleDefinition
import com.mechpuzzle.sim.model.PuzzleRecord

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LevelSelectScreen(
    puzzles: List<PuzzleDefinition>,
    unlockedIds: Set<String>,
    records: Map<String, PuzzleRecord>,
    onBack: () -> Unit,
    onSelectPuzzle: (PuzzleDefinition) -> Unit
) {
    val grouped = puzzles.groupBy { it.chapter }

    Scaffold(
        containerColor = AlchemicalColors.Background,
        topBar = {
            TopAppBar(
                title = { Text("Campaign Chapters", color = AlchemicalColors.BrassBright, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AlchemicalColors.Parchment)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AlchemicalColors.Surface)
            )
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            grouped.forEach { (chapter, chapterPuzzles) ->
                item(key = "chapter_$chapter") {
                    Text(
                        text = "CHAPTER $chapter",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = AlchemicalColors.Brass,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                    )
                }
                items(chapterPuzzles, key = { it.id }) { puzzle ->
                    val unlocked = puzzle.id in unlockedIds || (puzzle.chapter == 1 && puzzle.order == 1)
                    val record = records[puzzle.id]
                    Surface(
                        onClick = { if (unlocked) onSelectPuzzle(puzzle) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (unlocked) AlchemicalColors.Surface else AlchemicalColors.Surface.copy(alpha = 0.55f),
                        border = BorderStroke(
                            1.dp,
                            when {
                                record != null -> AlchemicalColors.Brass
                                unlocked -> AlchemicalColors.HexStroke
                                else -> AlchemicalColors.Background
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${puzzle.chapter}.${puzzle.order}  ${puzzle.title}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (unlocked) AlchemicalColors.Parchment else AlchemicalColors.MutedText
                                )
                                when {
                                    record != null -> Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = "Solved",
                                        tint = AlchemicalColors.ReagentGreen
                                    )
                                    !unlocked -> Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = "Locked",
                                        tint = AlchemicalColors.MutedText
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = puzzle.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = AlchemicalColors.MutedText
                            )
                            if (record != null) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    MetricPill("Cost", "${record.bestCost}G")
                                    MetricPill("Cycles", "${record.bestCycles}")
                                    MetricPill("Area", "${record.bestArea}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MetricPill(label: String, value: String) {
    Surface(
        color = AlchemicalColors.SurfaceElevated,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = AlchemicalColors.BrassBright,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
