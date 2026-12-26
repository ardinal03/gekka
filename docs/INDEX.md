# Documentation Index — Noctis (by AEX)

> **Token Rule**: Always start here. Open ONLY the targeted doc(s) below instead of scanning source files.

## Quick Router

| If your task involves... | Read this doc first |
| :--- | :--- |
| Product vision, target user, scope, non-goals | [PROJECT_BRIEF.md](./PROJECT_BRIEF.md) |
| Layers, packages, data flow, GPU/Camera pipeline | [ARCHITECTURE.md](./ARCHITECTURE.md) |
| Finding files, classes, interfaces, key functions | [CODEBASE_MAP.md](./CODEBASE_MAP.md) |
| Presets, `.cube` LUTs, shader uniforms, human sliders | [PRESET_SPEC.md](./PRESET_SPEC.md) |
| Galaxy Flagship 3-Tier support, lenses, Camera2 Extensions, Smart Hints, Pro Mode | [CAMERA2_S25U_SPEC.md](./CAMERA2_S25U_SPEC.md) |
| Brand identity, Compose screens, Leica dark theme, Signature Frame, ID/EN copy | [UI_UX_SPEC.md](./UI_UX_SPEC.md) |
| Dev loop, milestones, verification, deployment gate | [WORKFLOW.md](./WORKFLOW.md) |
| What is done, what is next, recent changes | [PROGRESS.md](./PROGRESS.md) |
| Full 4-module audit & hardening findings (58 items) | [AUDIT_REPORT.md](./AUDIT_REPORT.md) |
| Why a technical/product decision was made (ADRs) | [DECISIONS.md](./DECISIONS.md) |

## Workspace Customizations
- **Always-on Rule**: [AGENTS.md](../AGENTS.md)
- **Skills**:
  - `token-efficient-dev` — Core feature dev & doc-sync workflow
  - `preset-pipeline-authoring` — Presets, shaders, `.cube` LUTs, Gallery Editor parity
  - `s25u-camera2-engine` — Camera2, multi-lens, extensions, Smart Hints, Pro Mode
  - `doc-sync-guardian` — Mandatory post-task doc & workflow updater

## Current Project State
- **Brand & ID**: **Noctis** (*by AEX*) | Package: `com.aex.noctis` | Album: `DCIM/Noctis`
- **Supported Devices**: Tier 1 Hero (`Galaxy S25 Ultra`) | Tier 2 Verified (`Galaxy S22–S25 & Z Fold/Flip`) | Tier 3 Standard Android (`minSdk 31`)
- **Current Phase**: **ALL FEATURE MILESTONES (M0–M5) COMPLETE & GREEN (`ZERO_CODE_WARNINGS`)** — Ready for User Deployment Trigger (`M6: Device Calibration & Deployment`)
- **Local Verify Command**: `JAVA_HOME=/home/ardinal03/.jdks/jbr-21.0.13.1 ./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest :app:compileDebugKotlin`
- **Deployment Status**: **PAUSED** (Feature-first only until user triggers deployment)
