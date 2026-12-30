---
name: doc-sync-guardian
description: >-
  Post-task checklist, Single-Owner Boundary rules, FIFO changelog hygiene, and
  automated validation to sync docs/vertical/*, docs/horizontal/*, docs/maps/*,
  and docs/ops/* after completing any coding or design task.
---

# Documentation & Workflow Sync Guardian

Invoke this checklist at the end of EVERY completed task before replying to the user.

## Checklist
1. **Scan Touched Modules**: Run `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh` (or pass `<domain|data|engine|app>`) and `git status -s` to confirm created/modified/deleted files.
2. **Resolve Affected Docs**: Run `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for <changed-files...>` to see every Vertical, Horizontal, and Map doc impacted by your edits.
3. **Update Module Map (`docs/maps/<module>.md`)**:
   - Add new files, remove deleted files, record primary symbols & 1-line responsibility + unit test counterparts.
4. **Update Vertical & Horizontal Slices (Strict Single-Owner Boundary)**:
   - Contracts, data schemas, GLSL uniforms, thread/lifecycle invariants, design tokens -> `docs/horizontal/<layer>.md`
   - End-to-end flows, state transitions, edge-case & acceptance rules -> `docs/vertical/<feature>.md` (link to `horizontal/`, zero duplication)
5. **Update Operational Docs (`docs/ops/`)**:
   - `docs/ops/PROGRESS.md`: Append 1 dated changelog bullet and **prune any entry beyond 10** (FIFO cap; Git log is the permanent history).
   - `docs/ops/WORKFLOW.md`: Update only if workflow or verification steps evolved.
   - `docs/ops/DECISIONS.md`: Append a 1-row slice-tagged ADR for any new architectural/product decision.
6. **Enforce Zero-Clutter Hygiene**:
   - NEVER create `docs/archive/`.
   - Delete any temporary audit report, UI breakdown, or RFC doc once its findings are implemented and absorbed into `docs/vertical/*` or `docs/horizontal/*`.
7. **Run Automated Validator**:
   - Execute `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh` and fix all frontmatter, `max_lines`, FIFO-cap, root-cleanliness, or broken-link errors.
8. **Auto-Commit**: Stage ONLY task-related files (check `git status -s`) and commit cleanly on `main` (do NOT push unless user asks).

## Compression Rules (Token Discipline)
- Prefer Markdown tables and crisp bullets over prose paragraphs.
- Never paste full implementations into docs; document contracts, signatures, invariants, and paths only.
- Respect every file's YAML `max_lines` budget (`INDEX.md <= 90`, `PROGRESS.md <= 90`, Vertical/Horizontal slices `<= 180`).
