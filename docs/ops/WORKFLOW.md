---
id: ops/workflow
axis: ops
modules: [domain, data, engine, app]
applies_to:
  - "AGENTS.md"
  - ".agents/skills/**"
  - "docs/ops/WORKFLOW.md"
depends_on:
  - ops/progress
max_lines: 100
---
# Development Workflow & Hygiene Rules — Gekka (`com.aex.gekka`)

## 1. Context-Aware Feature Development Loop
Every coding, refactor, or bugfix task follows this exact cycle (enforced by `AGENTS.md` + `token-efficient-dev` + `doc-sync-guardian`):

1. **Resolve Targeted Context (Zero Full-Source Reads)**:
   - Start at [docs/INDEX.md](../INDEX.md) OR run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for <target-file-path>`.
   - Load **only** the matching 1 Vertical + 1 Horizontal + 1 Module Map (~8–12 KB total).
   - Read targeted line ranges (`StartLine`/`EndLine`) in source files only when directly editing or debugging.
2. **Scoped SRP Implementation**:
   - Respect the compiler-enforced 4-module dependency rule (`:domain` pure JVM <- `:data`, `:engine` <- `:app`).
   - Keep files focused and single-responsibility (target `<= ~180 LOC`).
3. **Local Verification (Single-Line Command)**:
   `JAVA_HOME=/home/ardinal03/.jdks/jbr-21.0.13.1 ./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest :data:lintDebug :engine:lintDebug :app:lintDebug`
   - Require **0 compiler warnings** and **0 Android Lint warnings**.
4. **Mandatory Doc Sync, Validation & Auto-Commit**:
   - Run `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh` to verify changed files/symbols.
   - Update ONLY the affected `docs/maps/<module>.md`, `docs/horizontal/<layer>.md`, `docs/vertical/<feature>.md`, `docs/ops/PROGRESS.md`, and `docs/ops/DECISIONS.md` (if a new architectural choice was made).
   - Run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh` and fix any frontmatter, line-budget, FIFO-cap, or broken-link error.
   - Stage changed files and create a clean Conventional Commit on `main` (NEVER push to remote unless explicitly requested).

## 2. Moving-Forward Documentation Hygiene Rules (`ADR-022`)
- **Zero Archive Clutter**: Never create a `docs/archive/` directory. Git tags and commit history are the permanent archive (`checkpoint/pre-docs-reset` preserves all legacy docs).
- **FIFO Changelog Cap**: `docs/ops/PROGRESS.md` keeps at most **10 recent changelog bullets**; drop the oldest entry whenever adding the 11th.
- **Ephemeral Audits & RFCs**: Any temporary audit report, UI breakdown, or RFC doc MUST be **deleted** in the closing commit once its findings/contracts are implemented and absorbed into the owning `docs/vertical/*` or `docs/horizontal/*` slice.
- **Strict Single-Owner Boundary**:
  - `horizontal/` owns contracts, schemas, GLSL uniforms, thread invariants, design tokens.
  - `vertical/` owns E2E user flows, state transitions, edge-case rules, and acceptance criteria (links to `horizontal/`, zero copy-paste).
  - `maps/` owns file paths, top-level symbols, 1-line responsibilities, and test counterparts.
  - `ops/` owns active state (`PROGRESS.md`), SOP (`WORKFLOW.md`), and slice-tagged ADRs (`DECISIONS.md`).

## 3. Release Signing & CI/CD Gate (`v1.0.0`)
- Release `v1.0.0` (`versionCode = 1`) signing plumbing, `keystore.properties.example`, `.github/workflows/ci.yml`, and `.github/workflows/release.yml` are ready (see [RELEASE_GUIDE.md](./RELEASE_GUIDE.md)).
- Never commit `.jks`/`.keystore`/`keystore.properties` files or secrets, and never `git push` or publish releases to GitHub/Play Store unless explicitly instructed by the user.
