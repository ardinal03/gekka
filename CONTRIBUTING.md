# Contributing to Gekka

Thank you for your interest in contributing to **Gekka** (*by AEX*)!

## Development Prerequisites

- **JDK 21** (JetBrains Runtime / Temurin 21)
- **Android SDK** (`compileSdk 37`, `minSdk 31`, `targetSdk 37`) configured via `local.properties` (`sdk.dir=/path/to/Android/Sdk`)
- **Gradle Wrapper** (`./gradlew`)

## Architecture & Guardrails

Gekka enforces a strict 4-module Clean Architecture:

- `:domain` — Pure Kotlin JVM models, policies, `.cube` LUT/crop math, Use Cases, and repository/gateway ports (zero Android imports).
- `:data` — DataStore preferences, atomic JSON preset catalog, scoped `DCIM/Gekka` MediaStore, EXIF GPS stripping, Signature Frame, and lossless `VideoTrimmer`.
- `:engine` — Adaptive Camera2 HAL, Camera2 Extensions, OpenGL ES 3.2 shaders & Halation FBO (`ShaderSources.kt`), `LiveLutVideoRecorder`, `ThermalMonitor`, and optical shutter PCM.
- `:app` — Jetpack Compose zero-pill UI, Activities, ViewModels, manual DI (`GekkaAppContainer`), and EN/ID localization resources.

Key engineering invariants (also enforced in `WholeAppIntegrityTest.kt`):
1. **Shared Color Pipeline**: Viewfinder preview, photo capture, live-LUT video, and Gallery Photo Editor MUST share identical GLSL math (`ShaderSources.kt`).
2. **Offline & Privacy**: Never add `INTERNET`, `READ_MEDIA_*`, `ACCESS_*_LOCATION`, or analytics/network SDKs.
3. **Bilingual Parity**: Every `<string>` / `<plurals>` key in `app/src/main/res/values/strings.xml` MUST have an exact Indonesian counterpart in `values-in/strings.xml`.
4. **SRP & Doc Sync**: Keep files focused (`<= ~180 LOC` target) and update the matching `docs/` slice when architecture, contracts, or user journeys change. See [docs/INDEX.md](docs/INDEX.md).

## Local Verification Checklist

Before opening a pull request, run:

```bash
./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest :data:lintDebug :engine:lintDebug :app:lintDebug --no-daemon
```

And validate documentation & release compilation:

```bash
bash .agents/skills/token-efficient-dev/scripts/check_docs.sh && ./gradlew :app:assembleRelease :app:lintVitalRelease --no-daemon
```

Zero compiler warnings and **0 Android Lint warnings** across `:data`, `:engine`, and `:app` are required to merge.

## Release Signing & Publishing (Maintainers)

Unified signed APK + Play Store AAB releases are published automatically when pushing a SemVer tag (`vX.Y.Z`) via [`.github/workflows/release.yml`](.github/workflows/release.yml).

See [docs/ops/RELEASE_GUIDE.md](docs/ops/RELEASE_GUIDE.md) for keystore generation, local `keystore.properties` setup (gitignored), and GitHub Actions Secrets configuration.
