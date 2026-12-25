# Mechanical Puzzle Android — Architecture

## Module Separation

The repository is split into two Gradle modules enforcing strict separation between deterministic simulation logic and Android presentation/persistence:

1. **`:core-sim` (Pure Kotlin JVM, Zero Android Imports)**
   - `hex/HexCoord.kt`: Axial `(q, r)` coordinates with derived cube coordinate `s = -q - r`, exact integer 60-degree CW/CCW rotations, and continuous world-space mapping (`1.0` unit between adjacent hex centers).
   - `model/DomainModels.kt` & `model/SchemaModels.kt`: Complete element taxonomy (Cardinals, Salt, 6 Metals, Quicksilver, Vitae/Mors, Quintessence), mechanisms, glyphs, instructions, and strict `kotlinx.serialization` schemas matching `puzzle.schema.json` and `save_file.schema.json`.
   - `engine/SimulationEngine.kt`: Deterministic 5-phase cycle stepper:
     1. **Input Phase (`t = 0.0`)**: Reagent spawning on clear pads, Grab/Drop execution, BFS connected-molecule calculation.
     2. **Motion Planning (`t = 0.0 -> 1.0`)**: Computes rigid-body linear & circular-arc `MotionPath`s and halts on `ArmConflict` if two arms pull the same bonded molecule inconsistently.
     3. **Swept Collision Detection (`CollisionDetector.kt`)**: Evaluates 8 sub-steps across `t in (0, 1]` for atom-atom, atom-post, and atom-wall overlaps. Arm shafts pass over glyphs and tracks freely.
     4. **End-of-Cycle Resolution (`GlyphProcessor.kt`)**: Snaps discrete coordinates, updates Area tracking, executes Passing/Mixed glyphs first, then Drop glyphs on unheld single atoms.
     5. **Product Check & Scoring (`ScoreCalculator.kt`)**: Matches unheld molecules against Product output pads (exact elements, bonds, rotation, no external bonds), increments delivered count, and triggers `VICTORY` at `targetProductCount` (6).
   - `sampleFrame(t)`: Produces continuous `RenderFrame` snapshots for both 60 FPS Compose Canvas animation and offscreen GIF loop recording.

2. **`:app` (Android Jetpack Compose + Room + Cloud Sync)**
   - `ui/board/HexBoardCanvas.kt` & `Camera2D.kt`: Hardware-accelerated Skia Canvas with pinch-to-zoom, two-finger pan, tap placement, continuous finger-drag Track Drawing Mode, floating radial quick-handle (rotate, length 1-3, delete), and animated crimson collision highlights.
   - `ui/palette/PartPalette.kt`: Collapsible tray displaying allowed mechanisms & glyphs with gold costs.
   - `ui/tape/TapeSequencer.kt`: Docked bottom timeline editor with per-arm rows, cycle playhead, touch instruction keypad, shift/copy/paste, Play/Pause, Step +1/-1, 1x/2x/4x speed, Reset, and Cycle Scrubber.
   - `export/GifExporter.kt`: Pure-Kotlin GIF89a LZW offscreen loop recorder writing 1 full loop to `FileProvider` for one-tap sharing.
   - `data/local/`: Room database (`solutions`, `puzzle_records`, `unlocked_puzzles`), `SaveFileSerializer`, `CampaignAssetLoader` (10 progressive JSON campaign puzzles), and `LocalProgressRepository`.
   - `data/sync/`: Unified `CloudSyncProvider` interface with `OfflineCloudSyncProvider`, `PlayGamesSnapshotProvider` (strictly PGS v2 `play-services-games-v2`), `DriveAppDataProvider` (Drive REST API v3 `drive.appdata`), `SaveFileMerger` (union unlocks + best-score-merge + latest solution timestamp), and `SyncManager`.
