# Gekka (by AEX) — Galaxy Flagship Camera Preset App (Workspace Rules)

## 1. Token-Saving Analysis Protocol (MANDATORY)
- **NEVER read full source files blindly** when analyzing features, architecture, or bugs.
- **Always start with `docs/INDEX.md`**, then open ONLY the specific reference doc needed (`docs/CODEBASE_MAP.md`, `docs/ARCHITECTURE.md`, `docs/PRESET_SPEC.md`, `docs/CAMERA2_S25U_SPEC.md`, `docs/UI_UX_SPEC.md`).
- Only read targeted line ranges (`StartLine`/`EndLine`) in source files when directly editing or debugging an exact implementation detail.

## 2. Mandatory Post-Task Documentation, Workflow Sync & Auto-Commit
After completing ANY task (feature, refactor, bugfix, schema change, or milestone step), you MUST complete these before ending the task:
1. `docs/CODEBASE_MAP.md` — update file paths, status (`[PLANNED]` -> `[ACTIVE]`), and primary symbols/responsibilities.
2. `docs/PROGRESS.md` — mark completed tasks, update current focus, and append a concise changelog entry.
3. `docs/WORKFLOW.md` — update milestone/workflow state if phase or procedure evolved.
4. Relevant domain spec (`docs/ARCHITECTURE.md`, `docs/PRESET_SPEC.md`, `docs/CAMERA2_S25U_SPEC.md`, `docs/UI_UX_SPEC.md`) if contracts, schemas, shader uniforms, or UI flows changed.
5. `docs/DECISIONS.md` — log any new architectural or product decision.
6. **Auto-Commit**: Once Gradle tests & Android Lint (`ZERO_CODE_WARNINGS`) pass and docs are synced, immediately stage and create a clean Conventional Commit on `main` (never push to remote unless explicitly requested).
- Keep all docs compact, structured, and tabular (high signal, low prose) to preserve token budget.

## 3. Strict Single Responsibility Principle (SRP — Small Focused Files)
- **Prefer many small, single-responsibility files over large multi-class / high-LOC files.**
- Every class, interface, Use Case, data adapter, GL helper, or distinct Compose UI component with its own responsibility MUST live in its own dedicated file (target `<= ~180 LOC` per file; avoid dumping multiple unrelated classes or UI sections into one file).
- Keep strict 4-module Clean Architecture boundaries (`:domain` pure JVM <- `:data`, `:engine` <- `:app` Presentation + `di/GekkaAppContainer`).

## 4. Feature-First Focus (NO Premature Deployment)
- **Do NOT work on deployment** (APK release signing, Play Store configs, CI/CD release pipelines, or unsolicited ADB device installs/probes) until the user explicitly triggers deployment.
- Focus exclusively on feature implementation, architecture, shader/preset quality, and local verification (Gradle compile / unit tests when the project is scaffolded).

## 5. Product & Engineering Guardrails
- **Brand & IDs**: App name **Gekka** (*by AEX*), package & `applicationId` `com.aex.gekka`, gallery album `DCIM/Gekka`, Golden Gecko-Camera emblem icon (stealthy gecko perched on a minimalist camera body with vertical 3-pinhole Gecko Eye lens, `#E5A93B` on `#000000`, adaptive & monochrome).
- **Target & Compatibility**: Personal-first (release-ready), 100% offline native Android app (`minSdk 31`, Kotlin + Jetpack Compose + Camera2/CameraX + OpenGL ES 3.2/AGSL). **Tiered Support**: Hero calibration for **Samsung Galaxy S25 Ultra**, Verified support for **Samsung Galaxy Flagships (S22–S25 & Z Fold/Flip)**, graceful Standard Mode on other Android 12+ Camera2 devices.
- **Surface UX**: Zero camera jargon. Users pick curated presets ("filter pintar") and adjust simple human sliders (*Kekuatan, Terang/Gelap, Hangat/Dingin, Tajam/Lembut*). Optional Leica-style Signature Frame (default OFF). Pro controls (ISO/Shutter/MF/WB/RAW) live strictly behind a hidden optional **Mode Pro** toggle (off by default).
- **Aesthetic & Language**: Dark Pro-Minimalist (AMOLED pure black + Warm Amber/Gold `#E5A93B`, Leica/Halide vibe, one-handed layout). Mixed language: aesthetic English preset names + clear casual Indonesian UI labels & Smart Hints.
- **Shared Color Pipeline**: Viewfinder preview, photo capture, video recording, and Gallery Re-Preset Editor MUST share the exact same color/LUT math so output is 100% consistent.
