# Mechanical Puzzle Android — Antigravity Workspace Rules
- Keep `core-sim` a pure Kotlin JVM module with ZERO Android framework imports.
- Every simulation rule (hex rotation, bonding, glyphs, piston extension, track movement, collision, scoring) must have passing JUnit 5 tests in `core-sim` before touching UI code.
- Use Kotlin, Jetpack Compose (Material 3), Coroutines/Flow, Room, and kotlinx.serialization.
- For Google Play Games Services, strictly use PGS v2 (`play-services-games-v2`); never use deprecated PGS v1 APIs.
- Never commit API keys, `google-services.json`, or keystores to Git; provide `.example` templates and document setup in `README.md`.
- Run `./gradlew :core-sim:test :app:assembleDebug` after every milestone to verify builds.
