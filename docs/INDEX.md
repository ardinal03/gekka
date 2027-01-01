---
id: index
axis: index
modules: [domain, data, engine, app]
applies_to: ["**"]
depends_on: []
max_lines: 70
max_bytes: 5500
---
# Gekka Documentation Index — Context Matrix Router

> **Mission**: Built for **camera newbies** — *"Pro Engine, Point-and-Shoot Simplicity"*.
> **Token Rule**: Resolve Direct slices first via `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for <path>` (`--for --changed`). Use `outline.sh <file>` before reading files `>400 L`.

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
| 12-item non-root S25U hardware/computational Next Enhancement pool & placement rules | [ROADMAP.md](./ops/ROADMAP.md) |
| Feature dev loop, `verify.sh`, `outline.sh`, ephemeral audit hygiene & release gate | [WORKFLOW.md](./ops/WORKFLOW.md) |
| Architectural Decision Records (`ADR-001`..`ADR-035`) tagged by slice | [DECISIONS.md](./ops/DECISIONS.md) |
| `v1.0.0` Keystore (`.jks`) creation, signed APK/AAB build & GitHub Release guide | [RELEASE_GUIDE.md](./ops/RELEASE_GUIDE.md) |

## 4. Project Snapshot & Tooling
- **Brand & IDs**: **Gekka** (*by AEX*) | `com.aex.gekka` | Album: `DCIM/Gekka` | Icon: Golden Gecko-Iris Aperture Lens (`ADR-032`)
- **Baseline**: `v1.0.0` (*Release-Ready + 35-Issue Hardening + 21-Bug E2E Stabilization*)
- **Context & Outline**: `check_docs.sh --for <path|--changed>` | `outline.sh <file-or-basename>` | `check_docs.sh --budget`
- **Verify & Sync**: `verify.sh [--changed|--full|--docs]` | `refresh_tree.sh --changed` | `check_docs.sh --brief` | `check_docs.sh --append-progress "<summary>"`
- **Workspace Rules & Skills**: [AGENTS.md](../AGENTS.md) | `.agents/skills/{token-efficient-dev,doc-sync-guardian,preset-pipeline-authoring,s25u-camera2-engine}`
