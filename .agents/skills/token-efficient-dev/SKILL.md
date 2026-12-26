---
name: token-efficient-dev
description: >-
  Standard feature-development workflow for the S25 Ultra Camera Preset App.
  Use when starting any feature, refactor, or bugfix task to analyze via docs
  without full-source reads, implement cleanly without premature deployment,
  and synchronize all project docs and workflows upon completion.
---

# Token-Efficient Feature Development Runbook

Follow this exact sequence for every development task to minimize token usage and keep project knowledge permanently synchronized.

## Step 1: Index-First Context Loading (No Full-Source Reads)
1. Read `docs/INDEX.md` to locate the exact spec file(s) for the task.
2. Read only the relevant spec(s):
   - Architecture / wiring -> `docs/ARCHITECTURE.md`
   - File locations & symbols -> `docs/CODEBASE_MAP.md`
   - Presets / LUTs / sliders / shaders -> `docs/PRESET_SPEC.md`
   - Camera2 / lenses / extensions / Smart Hints / Pro Mode -> `docs/CAMERA2_S25U_SPEC.md`
   - Screens / Compose UI / copy / theme -> `docs/UI_UX_SPEC.md`
3. Only open source files for the exact lines you need to modify (use `StartLine`/`EndLine` or search symbols first).

## Step 2: Scoped Implementation (No Deployment Distractions)
1. Implement strictly within the target Clean Architecture layer defined in `docs/ARCHITECTURE.md`.
2. Reuse shared contracts (e.g., `CameraPreset`, `ColorGradeParams`, shared GLSL shader uniforms) rather than duplicating logic.
3. Do NOT touch release signing, Play Store configs, or ADB deployment unless the user explicitly asks for deployment.

## Step 3: Local Verification
1. When Android Gradle project exists, verify with local compilation and unit tests only (single-line shell command):
   `./gradlew testDebugUnitTest compileDebugKotlin`
2. Fix all compile/test errors in a single batched pass before re-running.

## Step 4: Mandatory Post-Task Sync
1. Run the codebase map helper to extract a compact file/symbol summary without reading full files:
   `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh`
2. Update `docs/CODEBASE_MAP.md`, `docs/PROGRESS.md`, `docs/WORKFLOW.md`, and any modified domain spec (`docs/*.md`).
3. If an architectural choice was made, append a 3-line ADR entry to `docs/DECISIONS.md`.
