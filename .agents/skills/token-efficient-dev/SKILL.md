---
name: token-efficient-dev
description: >-
  Gekka context-first dev loop: Direct slice routing, outline.sh (>400 L), verify.sh, and doc sync.
---

# Token-Efficient Context-Aware Development Runbook

Follow this sequence for every coding, docs, or site task to minimize token usage.

## Step 1: Resolve Direct Context (Zero Full-Source Reads)
1. Run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for <target-path>` (or `--for --changed`).
2. Load **only** `[LOAD NOW — Direct]` docs. Load `[OPTIONAL — Cross-Layer Deps]` only when crossing layers.
3. For files `>400 L`, run `bash .agents/skills/token-efficient-dev/scripts/outline.sh <file-or-basename>` (or `--find <pattern>`) first, then `read_file` with targeted `StartLine`/`EndLine`.
4. For `*.cube` LUTs, read `StartLine=1..15` header only. For non-Android paths (`site/**`, `.github/**`, `*.md`), skip Android slices & Gradle.

## Step 2: Scoped SRP Implementation (No Premature Deployment)
1. Implement strictly within the 4-module Clean Architecture (`docs/horizontal/architecture.md`) and keep files `<= ~180 LOC`.
2. Reuse shared contracts (`CameraPreset`, `ColorGradeParams`, `ShaderSources.kt`, `GekkaExpressiveSlider`).
3. Do NOT touch release signing, Play Store configs, or ADB deployment unless explicitly requested.

## Step 3: Local Verification
- Iterative multi-step edits: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --changed`
- Small 1-shot code edits & final pre-commit gate: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full` (4-module tests + 3-module `lintDebug` + SARIF 0-warning gate + Kotlin `^w: ` scan + `check_docs.sh`)
- Docs/site-only edits: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --docs`

## Step 4: Post-Task Doc Sync & Auto-Commit
1. Run `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh --changed` and update only affected `docs/maps/<module>.md` + `vertical/`/`horizontal/`.
2. Prepend changelog bullet via `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --append-progress "YYYY-MM-DD|<summary>"` (enforces `<= 260 chars` & FIFO 10).
3. Offload to `flash` subagent (`TypeName="self"`, `Model="flash"`, `Role="Docs Sync Writer"`) via `check_docs.sh --brief` **only** when main context is heavy OR `>=2` prose slices need updates.
4. Run `check_docs.sh` (0 errors) and commit cleanly on `main` (never `git push` unless asked).
