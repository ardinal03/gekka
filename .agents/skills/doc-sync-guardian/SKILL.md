---
name: doc-sync-guardian
description: >-
  Post-task checklist and compression rules to update docs/CODEBASE_MAP.md,
  docs/PROGRESS.md, docs/WORKFLOW.md, and domain specs after completing any
  coding or design task so future analysis stays token-efficient.
---

# Documentation & Workflow Sync Guardian

Invoke this checklist at the end of EVERY completed task before replying to the user.

## Checklist
1. **Scan Changes**: Run `bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh` (or `git status -s`) to confirm all created/modified/deleted files.
2. **Update `docs/CODEBASE_MAP.md`**:
   - Add new files, remove deleted files, flip `[PLANNED]` -> `[ACTIVE]`.
   - Record key class/interface names and 1-line responsibility + key methods so future agents never need to read the whole file to understand its API.
3. **Update `docs/PROGRESS.md`**:
   - Check off completed deliverables, update `Current Phase` and `Next Recommended Task`, add a 1-bullet dated entry to the Changelog.
4. **Update `docs/WORKFLOW.md`**:
   - Reflect any workflow refinements, new local verification commands, or milestone transitions.
5. **Update Affected Domain Specs**:
   - Schema/shader/catalog change -> `docs/PRESET_SPEC.md`
   - Camera/lens/hint/extension change -> `docs/CAMERA2_S25U_SPEC.md`
   - Screen/theme/copy change -> `docs/UI_UX_SPEC.md`
   - Package/layer/dependency change -> `docs/ARCHITECTURE.md`
   - New architectural choice -> append ADR to `docs/DECISIONS.md`
6. **Auto-Commit**: Verify `git status -s` is clean of build artifacts and commit immediately with a crisp Conventional Commit message (do NOT push unless user explicitly asks).

## Compression Rules (Token Discipline)
- Prefer Markdown tables and short bullets over paragraphs.
- Never paste full code implementations into docs; document **contracts, signatures, data shapes, invariants, and file paths** only.
- Keep `docs/INDEX.md` under 60 lines.
