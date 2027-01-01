---
name: doc-sync-guardian
description: >-
  Post-task doc sync: Single-Owner Boundary, max_bytes/FIFO-10 caps, --brief offload, and check_docs.sh.
---

# Documentation & Workflow Sync Guardian

Invoke this checklist at the end of EVERY completed task before replying to the user.

## Checklist
1. **Scan Touched Files**: Run `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh --changed` and `git status -s`.
2. **Resolve Affected Docs**: Run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for --changed` to identify `[LOAD NOW — Direct]` docs.
3. **Conditional Flash Offload**: Spawn `flash` (`TypeName="self"`, `Model="flash"`, `Role="Docs Sync Writer"`) with `check_docs.sh --brief` output **ONLY** when main context is heavy OR `>=2` prose slices (`vertical/`/`horizontal/`) need updates. Single-map + `--append-progress` updates run directly in 1 batch.
4. **Update Module Map (`docs/maps/<module>.md`)**: Add new files, remove deleted files, record primary symbols, 1-line responsibility & test counterparts.
5. **Update Slices (Single-Owner Boundary)**:
   - Contracts, schemas, GLSL uniforms, thread invariants, design tokens -> `docs/horizontal/<layer>.md`
   - E2E flows, state transitions, edge-case & acceptance rules -> `docs/vertical/<feature>.md` (link to `horizontal/`, zero duplication)
6. **Update Operational Docs (`docs/ops/`)**:
   - `PROGRESS.md`: Run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --append-progress "YYYY-MM-DD|<summary>"` (`<= 260 chars`, FIFO max 10).
   - `WORKFLOW.md`: Update only if workflow or verification steps changed.
   - `DECISIONS.md`: Append a 1-row slice-tagged ADR for any new architectural/product decision.
7. **Zero-Clutter & Byte Budgets**:
   - NEVER create `docs/archive/`. Delete temporary audit/RFC docs in the closing commit once absorbed.
   - Run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh` (and `--budget` if near limits) -> 0 errors (`max_lines`, `max_bytes`, `<= 280 chars/bullet`, FIFO 10, links).
8. **Auto-Commit**: Stage ONLY task-related files and commit cleanly on `main` (never `git push` unless asked).
