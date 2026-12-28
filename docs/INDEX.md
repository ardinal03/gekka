# Documentation Index — Gekka (by AEX)

> **Token Rule**: Always start here. Open **[GEKKA_CAMERA_SPEC.md](./GEKKA_CAMERA_SPEC.md)** first as the single canonical specification, or the targeted operational doc below instead of scanning source files.

## Quick Router

| If your task involves... | Read this doc first |
| :--- | :--- |
| **Canonical Master Spec (v3 Final)** — Product, Architecture, 17 Presets, Optical FX, S25U Automation, UI/UX, `Lanjutan & Lab`, Verification Ledger & Diff | **[GEKKA_CAMERA_SPEC.md](./GEKKA_CAMERA_SPEC.md)** |
| **UI Component Map & Newbie UX Audit** — Atomic-to-screen UI inventory, verified behaviors, newbie UX improvements & `[TBD]` ledger | **[UI_COMPONENT_AUDIT.md](./UI_COMPONENT_AUDIT.md)** |
| **Mode Edit Gallery UI Breakdown (`E1`–`E7`)** — Atomic component-by-component design & decision doc for Gallery Editor | **[EDITOR_UI_BREAKDOWN.md](./EDITOR_UI_BREAKDOWN.md)** |
| Finding files, classes, interfaces, key functions | [CODEBASE_MAP.md](./CODEBASE_MAP.md) |
| Dev loop, milestones, verification, deployment gate | [WORKFLOW.md](./WORKFLOW.md) |
| What is done, what is next, recent changes | [PROGRESS.md](./PROGRESS.md) |
| Full 4-module audit & hardening findings (58 items) | [AUDIT_REPORT.md](./AUDIT_REPORT.md) |
| Whole-app surgical hardening, EN/ID localization & typography audit (38 items, all DONE) | [SURGICAL_HARDENING_AUDIT.md](./SURGICAL_HARDENING_AUDIT.md) |
| Why a technical/product decision was made (ADRs) | [DECISIONS.md](./DECISIONS.md) |
| *Historical / Superseded domain specs & draft RFC (archived)* | [PROJECT_BRIEF.md](./PROJECT_BRIEF.md), [ARCHITECTURE.md](./ARCHITECTURE.md), [PRESET_SPEC.md](./PRESET_SPEC.md), [CAMERA2_S25U_SPEC.md](./CAMERA2_S25U_SPEC.md), [UI_UX_SPEC.md](./UI_UX_SPEC.md), [NEW_RFC.md](./NEW_RFC.md) |

## Workspace Customizations
- **Always-on Rule**: [AGENTS.md](../AGENTS.md)
- **Skills**:
  - `token-efficient-dev` — Core feature dev & doc-sync workflow
  - `preset-pipeline-authoring` — Presets, shaders, `.cube` LUTs, Gallery Editor parity
  - `s25u-camera2-engine` — Camera2, multi-lens, extensions, Smart Hints, Pro Mode
  - `doc-sync-guardian` — Mandatory post-task doc & workflow updater

## Current Project State
- **Brand & ID**: **Gekka** (*by AEX*) | App ID: `com.aex.gekka` | Album: `DCIM/Gekka` | Icon: Golden Gecko-Camera Emblem (gecko perched on camera + pinhole-slit eye lens)
- **Supported Devices**: Tier 1 Hero (`Galaxy S25 Ultra`) | Tier 2 Verified (`Galaxy S22–S25 & Z Fold/Flip`) | Tier 3 Standard Android (`minSdk 31`)
- **Current Phase**: **M0–M6 + V3-A..V3-D 100% Complete & Live-Verified on Galaxy S25 Ultra (`SM-S938B` / Android 17)** (`ZERO_COMPILER_WARNINGS`, `ZERO_LINT_WARNINGS`, R8 GREEN)
- **Local Verify Command**: `JAVA_HOME=/home/ardinal03/.jdks/jbr-21.0.13.1 ./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest :app:compileDebugKotlin`
- **Deployment Status**: **PAUSED** (Feature-first only until user triggers deployment)
