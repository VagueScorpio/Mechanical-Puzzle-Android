# Mechanical Puzzle Android

A native Android hexagonal-grid mechanical alchemy puzzle game inspired by *Opus Magnum*, built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room**, and a pure-Kotlin deterministic simulation engine (`:core-sim`).

## Features

- **Deterministic Hex Simulation Engine (`:core-sim`)**:
  - Axial/Cube coordinate math (`q + r + s = 0`) with exact 60° CW/CCW integer rotations.
  - All 15 elements (Air, Fire, Water, Earth, Salt, Quicksilver, Lead→Gold metal ladder, Vitae, Mors, Quintessence).
  - All 7 mechanisms (1/2/3/6-grip Arms, Piston Arm 1–3, linear & closed-loop Tracks, Elemental Wheel) and all 12 glyphs with Passing, Mixed, and Drop semantics.
  - 5-phase deterministic cycle resolution, 8-substep swept circle collision detection, arm conflict detection, `RESET`/`REPEAT` expansion, and Cost/Cycles/Area scoring.
- **10-Level Progressive Campaign**: 3 Chapters bundled as JSON assets (`app/src/main/assets/puzzles/`), backed by offline-first Room storage supporting multiple named solutions per puzzle.
- **Touch-First Hex Workshop (`:app`)**:
  - Hardware-accelerated Skia `Canvas` with pinch-to-zoom, two-finger pan, 60 FPS sub-cycle animation, radial selection quick-handle, finger-drag Track Drawing Mode, and crimson collision highlights.
  - Docked bottom Instruction Tape Sequencer with Play/Pause, Step +1/-1, 1x/2x/4x speed, Cycle Scrubber, shift/copy/paste, and compact touch symbol keypad.
  - Built-in pure-Kotlin **GIF89a Loop Exporter** from the Victory Overlay.
- **Dual Cloud Save Support**: Offline-first local Room saves with selectable **Google Play Games Services v2** (`SnapshotsClient`) or **Google Drive `appDataFolder`** sync using best-score-merge conflict resolution.

## Building & Testing

```bash
# Run pure-JVM simulation unit tests (no emulator required)
./gradlew :core-sim:test

# Run Android app unit tests (including SaveFileMerger tests) and assemble Debug APK
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

## Cloud Save Setup (Google Play Console & Google Cloud Console)

Never commit API keys, `google-services.json`, or release keystores to Git. Copy the provided `.example` templates (`app/google-services.json.example`, `cloud-sync.properties.example`) locally.

### Option A: Google Play Games Services v2 (Recommended for Play Store)
1. In **Google Play Console**, open your app → **Grow** → **Play Games Services** → **Setup and management** → **Configuration**.
2. Create or link a **Google Cloud Project** and enable **Saved Games** under **Properties**.
3. Under **Credentials**, add an **Android OAuth 2.0 client** using package name `com.mechpuzzle.app` and your signing key's SHA-1 fingerprint (`./gradlew signingReport`).
4. Copy the numeric **Project ID** into `app/src/main/res/values/strings.xml` under `game_services_project_id`.
5. Add your Google account under **Testers** in Play Console, then select **Google Play Games Services v2** in the in-app **Cloud Sync & Settings** screen.

### Option B: Google Drive `appDataFolder` API (Open-Source / No Play Console Required)
1. In **Google Cloud Console**, create a project and enable the **Google Drive API**.
2. Configure the **OAuth consent screen** (External or Internal) and add the restricted scope:
   `https://www.googleapis.com/auth/drive.appdata`
3. Under **APIs & Services → Credentials**, create an **Android OAuth 2.0 Client ID** with package name `com.mechpuzzle.app` and your debug/release SHA-1 certificate fingerprint.
4. Select **Google Drive AppData** in **Cloud Sync & Settings**, tap **Sign In** to authorize `drive.appdata`, and tap **Sync Now** to merge and upload `progress.json` into your hidden private Drive AppData folder.

## Project Architecture

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for full module and simulation details.
