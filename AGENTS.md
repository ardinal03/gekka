# Gekka (by AEX) — Workspace Rules

## 1. Context-First Token Discipline (MANDATORY)
- **NEVER read full source files blindly.** Run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for <path>` (or start at `docs/INDEX.md`) and load **only** `[LOAD NOW — Direct]` slices.
- For files `>400 L`, run `bash .agents/skills/token-efficient-dev/scripts/outline.sh <file>` first, then `read_file` with targeted `StartLine`/`EndLine`.
- For `*.cube` LUTs, read `StartLine=1..15` header only.

## 2. Architecture, SRP & Feature-First Focus
- **4-Module Clean Arch**: `:domain` (pure JVM + `javax.inject`) <- `:data`, `:engine` <- `:app` (Compose + Dagger Hilt 2.61 + KSP 2.3.16; Multi-Activity preserved). Keep files single-responsibility (`<= ~180 LOC`).
- **No Premature Deployment**: NEVER touch release signing, Play Store configs, CI/CD release triggers, unsolicited ADB installs/probes, or `git push` unless explicitly requested.

## 3. Product Guardrails
- **Brand & Target**: **Gekka** (*by AEX*), `com.aex.gekka`, `DCIM/Gekka`, `minSdk 31`, 100% offline native Android (Kotlin + Compose + Camera2 + GLES 3.2), Gecko-Iris Aperture Lens icon (`ADR-032`). Tiered support: S25 Ultra hero, Galaxy S22–S25/Z verified, Standard Android fallback.
- **UX & Pipeline**: Newbie-first Dark Pro-Minimalist (`#000000` + `#E5A93B`, zero-pill chrome, EN/ID localized): 17 `17³` `.cube` presets + 4 human sliders + 3 Optical FX + hidden `Settings > Lanjutan & Lab`. Shared `ShaderSources.kt` GLSL math across viewfinder, photo, live-LUT video, and Editor.

## 4. Verification, Doc Sync & Auto-Commit
- **Verify**: Run `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full` for code changes (`--docs` for docs/site-only) -> 0 test/Kotlin/SARIF lint warnings + 0 doc errors.
- **Doc Sync**: Update affected `docs/maps/<module>.md`, `vertical/`/`horizontal/` (Single-Owner Boundary), `check_docs.sh --append-progress` (FIFO 10, `<= 260 chars`), and `DECISIONS.md` (if ADR). NEVER create `docs/archive/`.
- **Auto-Commit**: Stage task files and commit cleanly on `main` (never `git push`).
