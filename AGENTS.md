# Gekka (by AEX) — Galaxy Flagship Camera Preset App (Workspace Rules)

## 1. Context-Aware Token-Saving Protocol (MANDATORY)
- **NEVER read full source files blindly** when analyzing features, architecture, or bugs.
- **Always start with `docs/INDEX.md`** (or run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for <file-path>`), then load **ONLY** the matching Vertical slice (`docs/vertical/*.md`), Horizontal slice (`docs/horizontal/*.md`), and Module Map (`docs/maps/<module>.md`).
- Only read targeted line ranges (`StartLine`/`EndLine`) in source files when directly editing or debugging an exact implementation detail.

## 2. Mandatory Post-Task Doc Sync, Hygiene & Auto-Commit
After completing ANY task (feature, refactor, bugfix, schema change, or milestone step), complete these steps before ending the task:
1. **Update Affected Module Map**: Update ONLY the modified `docs/maps/{domain,data,engine,app}.md` (verify via `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh <module>`).
2. **Update Affected Vertical & Horizontal Slices** (Strict Single-Owner Boundary — zero duplication):
   - Contracts, schemas, GLSL uniforms, thread/lifecycle invariants, design tokens -> `docs/horizontal/*.md`
   - End-to-end user journeys, state flows, acceptance & edge-case rules -> `docs/vertical/*.md` (link to `horizontal/`, never copy schemas)
3. **Update Operational Docs (`docs/ops/`)**:
   - `docs/ops/PROGRESS.md` — keep **FIFO max 10 recent changelog bullets** (drop the 11th oldest; Git history is the permanent log).
   - `docs/ops/WORKFLOW.md` — update only if dev workflow or verification rules changed.
   - `docs/ops/DECISIONS.md` — append a 1-row slice-tagged ADR for any new architectural/product decision.
4. **Zero-Clutter Hygiene**:
   - NEVER create `docs/archive/`. Any temporary audit, UI breakdown, or RFC doc MUST be deleted in the closing commit once implemented and absorbed into `docs/vertical/*` or `docs/horizontal/*`.
   - Run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh` and ensure **0 errors** (valid YAML frontmatter, hard line budgets, zero broken links, FIFO cap).
5. **Auto-Commit**: Once Gradle tests, Android Lint (`ZERO_CODE_WARNINGS`), and `check_docs.sh` pass, immediately stage changed files and create a clean Conventional Commit on `main` (never push to remote unless explicitly requested).

## 3. Strict Single Responsibility Principle (SRP — Small Focused Files)
- **Prefer many small, single-responsibility files over large multi-class / high-LOC files.**
- Every class, interface, Use Case, data adapter, GL helper, or distinct Compose UI component with its own responsibility MUST live in its own dedicated file (target `<= ~180 LOC` per file).
- Keep strict 4-module Clean Architecture boundaries (`:domain` pure JVM <- `:data`, `:engine` <- `:app` Presentation + `di/GekkaAppContainer`).

## 4. Feature-First Focus (NO Premature Deployment)
- **Do NOT work on deployment** (APK release signing, Play Store configs, CI/CD release pipelines, or unsolicited ADB device installs/probes) until the user explicitly triggers deployment.
- Focus exclusively on feature implementation, architecture, shader/preset quality, and local verification (Gradle unit tests + Android Lint).

## 5. Product & Engineering Guardrails
- **Brand & IDs**: App name **Gekka** (*by AEX*), package & `applicationId` `com.aex.gekka`, gallery album `DCIM/Gekka`, Golden Gecko-Camera emblem icon (stealthy gecko perched on minimalist camera body with vertical 3-pinhole Gecko Eye lens, `#E5A93B` on `#000000`, adaptive & monochrome).
- **Target & Compatibility**: Personal-first (release-ready), 100% offline native Android app (`minSdk 31`, Kotlin + Jetpack Compose + Camera2 + OpenGL ES 3.2). **Tiered Support**: Hero calibration for **Samsung Galaxy S25 Ultra**, Verified support for **Samsung Galaxy Flagships (S22–S25 & Z Fold/Flip)**, graceful Standard Mode on other Android 12+ Camera2 devices.
- **Surface UX (Newbie-First, Pro-Grade Output)**: Built specifically for **everyday camera newbies who know nothing about camera settings yet want effortless pro-photographer-grade results**. Curated 17 film/digicam presets backed by precision bundled `17³` `.cube` 3D LUTs + 2-word situation micro-tags + 4 simple human sliders (*Kekuatan, Terang/Gelap, Hangat/Dingin, Tajam/Lembut*) + 3 Optical FX toggles (ID: *Tekstur, Pendar, Tanggal* / EN: *Grain, Glow, Date*) backed by multi-pass optical Halation & organic film grain. Optional clean zero-jargon Signature Frame (default OFF) and effortless Gallery Editor (`Preset` open by default + simple `Potong` Crop & Straighten). Technical controls (`ISO`/`SS`/`MF`/`WB`, `.cube` LUT import) live strictly behind collapsible `Settings > Lanjutan & Lab` (OFF by default).
- **Aesthetic & Language**: Dark Pro-Minimalist (AMOLED `#000000` + Warm Amber `#E5A93B`, zero-pill seamless chrome, one-handed layout). Mixed language: aesthetic English preset names + full EN/ID localized UI & casual Indonesian Smart Hints.
- **Shared Color Pipeline**: Viewfinder preview, photo capture, live-LUT video recording, and Gallery Re-Preset Editor MUST share identical GLSL color/LUT math (`ShaderSources.kt`).
