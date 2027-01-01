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
max_lines: 80
max_bytes: 5500
---
# Development Workflow & Hygiene Rules — Gekka (`com.aex.gekka`)

## 1. Context-Aware Feature Loop (Workflow v2)
1. **Resolve Direct Context**: Run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for <target-path>` (or `--for --changed`). Load **only** `[LOAD NOW — Direct]` docs; load `[OPTIONAL]` deps only when crossing module/layer boundaries. Non-Android paths (`site/**`, `.github/**`, `*.md`) skip Android slices and Gradle.
2. **Targeted Reads**: For files `>400 L`, run `bash .agents/skills/token-efficient-dev/scripts/outline.sh <file-or-basename>` (or `--find <pattern>`) first, then `read_file` with `StartLine`/`EndLine`. For `*.cube` LUTs, read `StartLine=1..15` only.
3. **Scoped SRP Implementation**: Respect 4-module Clean Architecture (`:domain` pure JVM <- `:data`, `:engine` <- `:app`) and `<= ~180 LOC` per file.
4. **Token-Efficient Verification**:
   - Iterative multi-step edits: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --changed` (smart-routes module tests or skips Gradle for docs/site).
   - Small 1-shot code edits & final pre-commit gate: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --full` (4-module tests + 3-module `lintDebug` + SARIF 0-warning gate + Kotlin `^w: ` scan + `check_docs.sh`).
   - Docs/site-only edits: `bash .agents/skills/token-efficient-dev/scripts/verify.sh --docs`.
5. **Mandatory Doc Sync & Auto-Commit**:
   - Inspect changes via `refresh_tree.sh --changed` and update affected `docs/maps/<module>.md` + `vertical/`/`horizontal/` slices.
   - Prepend changelog entry via `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --append-progress "YYYY-MM-DD|<summary>"` (enforces `<= 260 chars` & FIFO 10).
   - **Conditional Flash Offload**: Spawn `flash` subagent (`TypeName="self"`, `Model="flash"`, `Role="Docs Sync Writer"`) using `check_docs.sh --brief` **ONLY** when main context is heavy OR `>=2` prose slices (`vertical/`/`horizontal/`) need updates. Single-map + `--append-progress` updates run directly in 1 batch.
   - Run `check_docs.sh` (0 errors) and commit cleanly on `main` (never `git push` unless asked).

## 2. Documentation Hygiene & Byte Budgets (`ADR-022`, `ADR-035`)
- **Zero Archive Clutter**: Never create `docs/archive/`. Delete temporary audits/RFCs in the closing commit once absorbed.
- **Byte & Line Caps** (enforced by `check_docs.sh` & `--budget`): `AGENTS.md <= 2.8 KB`, `INDEX.md <= 5.5 KB`, `PROGRESS.md <= 6.5 KB` (`<= 10` bullets, `<= 280 chars/bullet`), `DECISIONS.md <= 11.5 KB`, `ops/* <= 5.5 KB`, `vertical/` & `horizontal/ <= 11 KB`, `maps/ <= 14.5 KB`.
- **Single-Owner Boundary**: `horizontal/` owns contracts/schemas/GLSL/tokens; `vertical/` owns E2E flows/acceptance; `maps/` owns file paths/symbols/tests; `ops/` owns active state, SOP & ADRs.

## 3. Release Signing & CI/CD Gate (`v1.0.0`)
- Release `v1.0.0` signing (`keystore.properties.example`, `.github/workflows/{ci,release}.yml`) is documented in [RELEASE_GUIDE.md](./RELEASE_GUIDE.md). Never commit `.jks`/`.keystore`/`keystore.properties` or push releases unless explicitly instructed.
