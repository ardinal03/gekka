---
name: token-efficient-dev
description: >-
  Standard context-aware feature-development workflow for Gekka. Use when starting
  any feature, refactor, or bugfix task to resolve minimal Vertical/Horizontal/Map
  docs without full-source reads, implement cleanly without premature deployment,
  and synchronize + validate docs upon completion.
---

# Token-Efficient Context-Aware Development Runbook

Follow this sequence for every coding task to minimize token usage and keep project knowledge synchronized.

## Step 1: Context-Aware Slice Loading (Zero Full-Source Reads)
1. Read `docs/INDEX.md` OR run the context resolver for the file(s) you plan to touch:
   `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for <target-file-path>`
2. Load **only** the returned Vertical slice (`docs/vertical/*.md`), Horizontal layer contract (`docs/horizontal/*.md`), and per-module map (`docs/maps/<module>.md`).
3. Only open source files at targeted line ranges (`StartLine`/`EndLine`) when editing or debugging.

## Step 2: Scoped SRP Implementation (No Premature Deployment)
1. Implement strictly within the target Clean Architecture layer defined in `docs/horizontal/architecture.md`.
2. Reuse shared contracts (`CameraPreset`, `ColorGradeParams`, `ShaderSources.kt`, `GekkaExpressiveSlider`) instead of duplicating logic.
3. Keep files single-responsibility (`<= ~180 LOC`).
4. Do NOT touch release signing, Play Store configs, or ADB deployment unless explicitly requested by the user.

## Step 3: Local Verification
1. Verify with unit tests & Android Lint in one command:
   `JAVA_HOME=/home/ardinal03/.jdks/jbr-21.0.13.1 ./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest :data:lintDebug :engine:lintDebug :app:lintDebug`
2. Fix all compiler/test/lint warnings in a single batched pass before re-running.

## Step 4: Mandatory Post-Task Sync & Validation
1. Verify changed files & symbols for touched modules:
   `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh <module>`
2. Update ONLY affected `docs/maps/<module>.md`, `docs/horizontal/*.md`, `docs/vertical/*.md`, `docs/ops/PROGRESS.md` (FIFO max 10 bullets), and `docs/ops/DECISIONS.md` (if a new architectural choice was made).
3. Validate documentation integrity:
   `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh`
4. Commit cleanly on `main` (never push unless requested).
