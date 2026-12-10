# FotoLapor (development snapshot)

Offline-first Android application in Kotlin/Jetpack Compose. This private repository is a development snapshot; it is **not MVP-complete or release-ready**.

## Build

On Windows with JDK 17 and Android SDK API 36 installed:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleDebugAndroidTest
```

## Scope

The project contains the current app source, test fixtures, Gradle wrapper/configuration, and `todo-v2.md`. It does not include local emulator output, screenshots/log bundles, machine-specific `local.properties`, BMAD archives, or local tooling credentials.

Gate 2 remains `IN_PROGRESS`. Hardware validation remains deferred by owner approval. Inspect `todo-v2.md` and the tracked test sources for current scope; do not infer completion from a build alone.
