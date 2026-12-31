---
id: index
axis: index
modules: [domain, data, engine, app]
applies_to: ["**"]
depends_on: []
max_lines: 90
---
# Gekka Documentation Index — Context Matrix Router

> **Product Mission**: Built for **camera newbies who know nothing about camera settings yet want effortless pro-photographer-grade photos & videos** — *"Pro Engine, Point-and-Shoot Simplicity"*.
> **Token Rule**: Start here. Load **only** the 1 Vertical + 1 Horizontal + 1 Module Map matching your task (~8–12 KB) instead of reading source files blindly. Or run: `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for <file-path>`

## 1. Vertical Slices (End-to-End Features)
| Feature / User Journey | Primary Doc | Cross-Cutting Horizontal Deps |
| :--- | :--- | :--- |
| Camera viewfinder, 3-Tier lenses, 5 ratios, Tap-AF, Bg Develop, Thermal, Shutter Sound, Signature Frame | [camera-capture.md](./vertical/camera-capture.md) | [engine-layer.md](./horizontal/engine-layer.md), [domain-layer.md](./horizontal/domain-layer.md) |
| 17 presets, `Original`, custom presets, `.cube` 3D LUT, sliders, Optical FX (`Grain`/`Glow`/`Date Stamp`) | [presets-optical-fx.md](./vertical/presets-optical-fx.md) | [domain-layer.md](./horizontal/domain-layer.md), [engine-layer.md](./horizontal/engine-layer.md), [data-layer.md](./horizontal/data-layer.md) |
| 4K/FHD Live-LUT video recording, audio focus, mid-REC preset switching, MP4 commit/discard | [video-recording.md](./vertical/video-recording.md) | [engine-layer.md](./horizontal/engine-layer.md), [data-layer.md](./horizontal/data-layer.md) |
| In-app Gallery pager, video playback, Photo Picker, Re-Preset Editor, split-wipe, Undo/Redo, export | [gallery-photo-editor.md](./vertical/gallery-photo-editor.md) | [app-ui-system.md](./horizontal/app-ui-system.md), [data-layer.md](./horizontal/data-layer.md) |
| Smart Hints (`<=2Hz`, debounce/dismiss), `Party Flash` prompt, hidden `Mode Pro` & Extension bypass | [smart-hints-pro-mode.md](./vertical/smart-hints-pro-mode.md) | [domain-layer.md](./horizontal/domain-layer.md), [engine-layer.md](./horizontal/engine-layer.md) |
| `SettingsSheet`, `Lanjutan & Lab`, custom preset manager, Device Tier card, EN/ID localization | [settings-localization.md](./vertical/settings-localization.md) | [app-ui-system.md](./horizontal/app-ui-system.md), [data-layer.md](./horizontal/data-layer.md) |

## 2. Horizontal Slices (Architecture Layers & Module Maps)
| Layer / Scope | Architecture & Contracts | Symbol & Test Map |
| :--- | :--- | :--- |
| Cross-module architecture, 4-module dependency rule, 3-Tier Galaxy support, stack & non-goals | [architecture.md](./horizontal/architecture.md) | — |
| `:domain` — Pure JVM models, policies, math, Use Cases, repository/gateway ports | [domain-layer.md](./horizontal/domain-layer.md) | [domain.md](./maps/domain.md) |
| `:data` — DataStore, atomic JSON catalog, `.cube` IO, MediaStore, Gallery/EXIF, renderers | [data-layer.md](./horizontal/data-layer.md) | [data.md](./maps/data.md) |
| `:engine` — Camera2 HAL, Extensions, GLES 3.2 shaders/FBO, MediaRecorder, Thermal, Shutter PCM | [engine-layer.md](./horizontal/engine-layer.md) | [engine.md](./maps/engine.md) |
| `:app` — Compose theme, zero-pill UI kit, Activities, DI (`GekkaAppContainer`), EN/ID resources | [app-ui-system.md](./horizontal/app-ui-system.md) | [app.md](./maps/app.md) |

## 3. Operational Docs (`docs/ops/`)
| Purpose | Doc |
| :--- | :--- |
| Checkpoint baseline, milestone status & latest 10 changelog entries (FIFO cap) | [PROGRESS.md](./ops/PROGRESS.md) |
| Feature dev loop, local verification, ephemeral audit/RFC hygiene & deployment gate | [WORKFLOW.md](./ops/WORKFLOW.md) |
| Architectural Decision Records (`ADR-001`..`ADR-031`) tagged by slice | [DECISIONS.md](./ops/DECISIONS.md) |
| `v1.0.0` Keystore (`.jks`) creation, signed APK/AAB build & GitHub Release guide | [RELEASE_GUIDE.md](./ops/RELEASE_GUIDE.md) |

## 4. Path-to-Context Quick Routing
- `domain/src/main/kotlin/.../preset/**` -> [presets-optical-fx.md](./vertical/presets-optical-fx.md) + [domain-layer.md](./horizontal/domain-layer.md) + [domain.md](./maps/domain.md)
- `domain/src/main/kotlin/.../camera/**` -> [camera-capture.md](./vertical/camera-capture.md) + [domain-layer.md](./horizontal/domain-layer.md) + [domain.md](./maps/domain.md)
- `domain/src/main/kotlin/.../hints/**` -> [smart-hints-pro-mode.md](./vertical/smart-hints-pro-mode.md) + [domain-layer.md](./horizontal/domain-layer.md)
- `data/src/main/java/.../local/**` -> [presets-optical-fx.md](./vertical/presets-optical-fx.md) + [data-layer.md](./horizontal/data-layer.md) + [data.md](./maps/data.md)
- `data/src/main/java/.../media/**` -> [gallery-photo-editor.md](./vertical/gallery-photo-editor.md) + [data-layer.md](./horizontal/data-layer.md) + [data.md](./maps/data.md)
- `engine/src/main/java/.../camera/**` -> [camera-capture.md](./vertical/camera-capture.md) + [engine-layer.md](./horizontal/engine-layer.md) + [engine.md](./maps/engine.md)
- `engine/src/main/java/.../shader/**` -> [presets-optical-fx.md](./vertical/presets-optical-fx.md) + [engine-layer.md](./horizontal/engine-layer.md) + [engine.md](./maps/engine.md)
- `engine/src/main/java/.../video/**` -> [video-recording.md](./vertical/video-recording.md) + [engine-layer.md](./horizontal/engine-layer.md) + [engine.md](./maps/engine.md)
- `app/src/main/java/.../ui/camera/**` -> [camera-capture.md](./vertical/camera-capture.md) + [app-ui-system.md](./horizontal/app-ui-system.md) + [app.md](./maps/app.md)
- `app/src/main/java/.../ui/editor/**` -> [gallery-photo-editor.md](./vertical/gallery-photo-editor.md) + [app-ui-system.md](./horizontal/app-ui-system.md) + [app.md](./maps/app.md)
- `app/src/main/java/.../ui/settings/**` -> [settings-localization.md](./vertical/settings-localization.md) + [app-ui-system.md](./horizontal/app-ui-system.md) + [app.md](./maps/app.md)

## 5. Project Snapshot
- **Brand & IDs**: **Gekka** (*by AEX*) | `com.aex.gekka` | Album: `DCIM/Gekka` | Icon: Golden Gecko-Iris Aperture Lens (`#E5A93B` on Satin Obsidian)
- **Baseline**: `v1.0.0` (*Release-Ready + 35-Issue Deep Hardening*) — M0–M6 + V3-A..V3-D + `v3.2`–`v3.8` + `v1.0.0` hardening complete (`ZERO_COMPILER_WARNINGS`, `ZERO_LINT_WARNINGS`, R8 `4.5MB` APK / `5.8MB` AAB GREEN)
- **Verify**: `JAVA_HOME=/home/ardinal03/.jdks/jbr-21.0.13.1 ./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest :data:lintDebug :engine:lintDebug :app:lintDebug`
- **Release Readiness**: `v1.0.0` (`versionCode = 1`, optional `.jks` signing, `.github/workflows/{ci,release}.yml`; see [RELEASE_GUIDE.md](./ops/RELEASE_GUIDE.md); remote push explicit)
- **Workspace Rules & Skills**: [AGENTS.md](../AGENTS.md) | `.agents/skills/{token-efficient-dev,doc-sync-guardian,preset-pipeline-authoring,s25u-camera2-engine}`
