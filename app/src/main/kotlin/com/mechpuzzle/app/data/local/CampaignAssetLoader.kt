package com.mechpuzzle.app.data.local

import android.content.Context
import com.mechpuzzle.sim.levels.CampaignPuzzles
import com.mechpuzzle.sim.model.PuzzleDefinition

class CampaignAssetLoader(private val context: Context) {

    @Volatile
    private var cachedPuzzles: List<PuzzleDefinition>? = null

    fun loadAllPuzzles(): List<PuzzleDefinition> {
        cachedPuzzles?.let { return it }
        val loaded = try {
            val files = context.assets.list("puzzles")?.filter { it.endsWith(".json") }.orEmpty()
            files.mapNotNull { fileName ->
                runCatching {
                    context.assets.open("puzzles/$fileName").bufferedReader().use { reader ->
                        CampaignPuzzles.parsePuzzle(reader.readText())
                    }
                }.getOrNull()
            }.sortedWith(compareBy<PuzzleDefinition> { it.chapter }.thenBy { it.order })
        } catch (_: Exception) {
            emptyList()
        }
        val result = loaded.ifEmpty { CampaignPuzzles.builtInStarters }
        cachedPuzzles = result
        return result
    }

    fun getPuzzleById(id: String): PuzzleDefinition? =
        loadAllPuzzles().firstOrNull { it.id == id }
}
