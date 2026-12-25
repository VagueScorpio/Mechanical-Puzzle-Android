package com.mechpuzzle.sim.levels

import com.mechpuzzle.sim.model.PuzzleDefinition
import kotlinx.serialization.json.Json

object CampaignPuzzles {
    val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun parsePuzzle(rawJson: String): PuzzleDefinition =
        json.decodeFromString(PuzzleDefinition.serializer(), rawJson)

    val starterPuzzle1Json: String = """
        {
          "schemaVersion": 1,
          "id": "ch1_01_stabilized_water",
          "chapter": 1,
          "order": 1,
          "title": "Stabilized Water",
          "description": "Bond two Water atoms into a stable dimer.",
          "targetProductCount": 6,
          "allowedMechanisms": ["ARM_1", "ARM_2", "PISTON", "TRACK"],
          "allowedGlyphs": ["BONDING"],
          "reagents": [
            {
              "id": "reagent_water",
              "atoms": [
                { "id": "a1", "element": "WATER", "offset": { "q": 0, "r": 0 } }
              ],
              "bonds": []
            }
          ],
          "products": [
            {
              "id": "product_water_dimer",
              "atoms": [
                { "id": "p1", "element": "WATER", "offset": { "q": 0, "r": 0 } },
                { "id": "p2", "element": "WATER", "offset": { "q": 1, "r": 0 } }
              ],
              "bonds": [
                { "fromAtomId": "p1", "toAtomId": "p2", "type": "SINGLE" }
              ]
            }
          ],
          "chamberWalls": []
        }
    """.trimIndent()

    val starterPuzzle2Json: String = """
        {
          "schemaVersion": 1,
          "id": "ch1_02_refined_salt",
          "chapter": 1,
          "order": 2,
          "title": "Refined Salt",
          "description": "Calcify Fire and Earth into neutral Salt, then bond them together.",
          "targetProductCount": 6,
          "allowedMechanisms": ["ARM_1", "ARM_2", "ARM_3", "PISTON", "TRACK"],
          "allowedGlyphs": ["BONDING", "CALCIFICATION"],
          "reagents": [
            {
              "id": "reagent_fire",
              "atoms": [
                { "id": "f1", "element": "FIRE", "offset": { "q": 0, "r": 0 } }
              ],
              "bonds": []
            },
            {
              "id": "reagent_earth",
              "atoms": [
                { "id": "e1", "element": "EARTH", "offset": { "q": 0, "r": 0 } }
              ],
              "bonds": []
            }
          ],
          "products": [
            {
              "id": "product_salt_pair",
              "atoms": [
                { "id": "s1", "element": "SALT", "offset": { "q": 0, "r": 0 } },
                { "id": "s2", "element": "SALT", "offset": { "q": 1, "r": 0 } }
              ],
              "bonds": [
                { "fromAtomId": "s1", "toAtomId": "s2", "type": "SINGLE" }
              ]
            }
          ],
          "chamberWalls": []
        }
    """.trimIndent()

    val starterPuzzle3Json: String = """
        {
          "schemaVersion": 1,
          "id": "ch1_03_alchemical_tin",
          "chapter": 1,
          "order": 3,
          "title": "Alchemical Tin",
          "description": "Use Quicksilver on a Glyph of Projection to promote Lead into Tin.",
          "targetProductCount": 6,
          "allowedMechanisms": ["ARM_1", "ARM_2", "ARM_3", "PISTON", "TRACK"],
          "allowedGlyphs": ["BONDING", "CALCIFICATION", "PROJECTION"],
          "reagents": [
            {
              "id": "reagent_lead",
              "atoms": [
                { "id": "l1", "element": "LEAD", "offset": { "q": 0, "r": 0 } }
              ],
              "bonds": []
            },
            {
              "id": "reagent_quicksilver",
              "atoms": [
                { "id": "q1", "element": "QUICKSILVER", "offset": { "q": 0, "r": 0 } }
              ],
              "bonds": []
            }
          ],
          "products": [
            {
              "id": "product_tin",
              "atoms": [
                { "id": "t1", "element": "TIN", "offset": { "q": 0, "r": 0 } }
              ],
              "bonds": []
            }
          ],
          "chamberWalls": []
        }
    """.trimIndent()

    val builtInStarters: List<PuzzleDefinition> by lazy {
        listOf(
            parsePuzzle(starterPuzzle1Json),
            parsePuzzle(starterPuzzle2Json),
            parsePuzzle(starterPuzzle3Json)
        )
    }
}
