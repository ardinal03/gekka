#!/usr/bin/env bash
# Context-Aware Documentation Validator & Slice Resolver for Gekka
# Usage:
#   Validate all docs:   bash .agents/skills/token-efficient-dev/scripts/check_docs.sh
#   Resolve for paths:   bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for <path1> [path2 ...]
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)"

python3 - "$ROOT_DIR" "$@" <<'PY'
import os
import re
import sys
from pathlib import Path

root = Path(sys.argv[1]).resolve()
args = sys.argv[2:]
docs_dir = root / "docs"

REQUIRED_KEYS = {"id", "axis", "modules", "applies_to", "depends_on", "max_lines"}
ALLOWED_ROOT_DIRS = {"horizontal", "vertical", "maps", "ops"}
ALLOWED_ROOT_FILES = {"INDEX.md"}
VALID_AXES = {"index", "horizontal", "vertical", "map", "ops"}


def parse_frontmatter(path: Path):
    text = path.read_text(encoding="utf-8")
    lines = text.splitlines()
    if len(lines) < 3 or lines[0].strip() != "---":
        return None, lines, "missing opening '---' YAML frontmatter"
    end_idx = None
    for i in range(1, len(lines)):
        if lines[i].strip() == "---":
            end_idx = i
            break
    if end_idx is None:
        return None, lines, "missing closing '---' YAML frontmatter"

    meta = {}
    current_list_key = None
    for raw in lines[1:end_idx]:
        line = raw.rstrip()
        if not line.strip() or line.strip().startswith("#"):
            continue
        if line.startswith("  - ") or line.startswith("- "):
            if current_list_key is None:
                return None, lines, f"stray YAML list item: {line}"
            val = line.split("- ", 1)[1].strip().strip('"').strip("'")
            meta[current_list_key].append(val)
            continue
        current_list_key = None
        if ":" not in line:
            return None, lines, f"malformed YAML line: {line}"
        k, v = line.split(":", 1)
        k = k.strip()
        v = v.strip()
        if v == "":
            meta[k] = []
            current_list_key = k
        elif v.startswith("[") and v.endswith("]"):
            inner = v[1:-1].strip()
            if not inner:
                meta[k] = []
            else:
                meta[k] = [item.strip().strip('"').strip("'") for item in inner.split(",")]
        else:
            meta[k] = v.strip('"').strip("'")
    return meta, lines, None


def glob_to_regex(pattern: str) -> re.Pattern:
    pattern = pattern.replace("\\", "/")
    out = ["^"]
    i = 0
    n = len(pattern)
    while i < n:
        c = pattern[i]
        if c == "*":
            if i + 1 < n and pattern[i + 1] == "*":
                if i + 2 < n and pattern[i + 2] == "/":
                    out.append("(?:.*/)?")
                    i += 3
                else:
                    out.append(".*")
                    i += 2
            else:
                out.append("[^/]*")
                i += 1
        elif c == "?":
            out.append("[^/]")
            i += 1
        else:
            out.append(re.escape(c))
            i += 1
    out.append("$")
    return re.compile("".join(out))


def load_all_docs():
    docs = []
    errors = []
    for p in sorted(docs_dir.rglob("*.md")):
        meta, lines, err = parse_frontmatter(p)
        rel = p.relative_to(root).as_posix()
        if err:
            errors.append(f"{rel}: {err}")
            continue
        docs.append((p, rel, meta, lines))
    return docs, errors


if args and args[0] == "--for":
    targets = args[1:]
    if not targets:
        print("Usage: check_docs.sh --for <file-path> [file-path2 ...]", file=sys.stderr)
        sys.exit(2)
    docs, errors = load_all_docs()
    if errors:
        for e in errors:
            print(f"[ERR] {e}", file=sys.stderr)
        sys.exit(1)

    by_id = {meta.get("id"): (rel, meta) for _, rel, meta, _ in docs}
    matched_ids = set()
    for raw_t in targets:
        t = Path(raw_t)
        try:
            t_rel = t.resolve().relative_to(root).as_posix() if t.is_absolute() else raw_t.lstrip("./").replace("\\", "/")
        except ValueError:
            t_rel = raw_t.lstrip("./").replace("\\", "/")
        for _, rel, meta, _ in docs:
            if meta.get("axis") == "index":
                continue
            for pat in meta.get("applies_to", []):
                if glob_to_regex(pat).match(t_rel):
                    matched_ids.add(meta["id"])
                    break

    # Expand 1-hop dependencies
    dep_ids = set()
    for mid in list(matched_ids):
        _, meta = by_id[mid]
        for dep in meta.get("depends_on", []):
            if dep in by_id and dep not in matched_ids:
                dep_ids.add(dep)

    all_ids = matched_ids | dep_ids
    grouped = {"vertical": [], "horizontal": [], "map": [], "ops": []}
    for did in sorted(all_ids):
        rel, meta = by_id[did]
        ax = meta.get("axis", "ops")
        tag = "direct" if did in matched_ids else "dep"
        grouped.setdefault(ax, []).append(f"  - {rel} ({tag})")

    print(f"Context slice resolution for: {', '.join(targets)}")
    for label, key in [("VERTICAL", "vertical"), ("HORIZONTAL", "horizontal"), ("MAPS", "map"), ("OPS", "ops")]:
        items = grouped.get(key, [])
        if items:
            print(f"[{label}]")
            for item in items:
                print(item)
    if not all_ids:
        print("  (no specific slice matched — start from docs/INDEX.md)")
    sys.exit(0)

# Validation mode
errors = []

# 1. Check root docs/ cleanliness (no stray files, no docs/archive/)
for entry in sorted(docs_dir.iterdir()):
    if entry.is_dir():
        if entry.name not in ALLOWED_ROOT_DIRS:
            errors.append(f"docs/{entry.name}/: disallowed directory in docs/ (allowed: {sorted(ALLOWED_ROOT_DIRS)})")
    else:
        if entry.name not in ALLOWED_ROOT_FILES:
            errors.append(f"docs/{entry.name}: stray file in docs/ root (only INDEX.md allowed)")

# 2. Parse all docs
docs, parse_errs = load_all_docs()
errors.extend(parse_errs)

id_to_rel = {}
for p, rel, meta, lines in docs:
    missing = REQUIRED_KEYS - set(meta.keys())
    if missing:
        errors.append(f"{rel}: missing frontmatter keys {sorted(missing)}")
        continue

    doc_id = meta["id"]
    if doc_id in id_to_rel:
        errors.append(f"{rel}: duplicate id '{doc_id}' (already in {id_to_rel[doc_id]})")
    id_to_rel[doc_id] = rel

    axis = meta["axis"]
    if axis not in VALID_AXES:
        errors.append(f"{rel}: invalid axis '{axis}' (expected one of {sorted(VALID_AXES)})")

    try:
        max_lines = int(meta["max_lines"])
        if len(lines) > max_lines:
            errors.append(f"{rel}: exceeds max_lines budget ({len(lines)} > {max_lines})")
    except ValueError:
        errors.append(f"{rel}: max_lines '{meta['max_lines']}' is not an integer")

    # 3. Check relative markdown links
    link_re = re.compile(r"\[[^\]]+\]\((\.\.?/[^)#]+)(?:#[^)]*)?\)")
    for idx, line in enumerate(lines, start=1):
        for match in link_re.finditer(line):
            target = (p.parent / match.group(1)).resolve()
            if not target.exists():
                errors.append(f"{rel}:{idx}: broken link '{match.group(1)}'")

# 4. Check depends_on IDs
for _, rel, meta, _ in docs:
    for dep in meta.get("depends_on", []):
        if dep not in id_to_rel:
            errors.append(f"{rel}: unknown depends_on id '{dep}'")

# 5. Check FIFO cap (max 10 bullets) in docs/ops/PROGRESS.md
progress_path = docs_dir / "ops" / "PROGRESS.md"
if progress_path.exists():
    in_changelog = False
    bullets = 0
    for line in progress_path.read_text(encoding="utf-8").splitlines():
        if line.startswith("## Recent Changelog"):
            in_changelog = True
            continue
        if in_changelog and line.startswith("## "):
            break
        if in_changelog and line.lstrip().startswith("- "):
            bullets += 1
    if bullets > 10:
        errors.append(f"docs/ops/PROGRESS.md: changelog exceeds FIFO cap ({bullets} > 10 entries)")

if errors:
    print(f"DOC VALIDATION FAILED ({len(errors)} issue(s)):", file=sys.stderr)
    for e in errors:
        print(f"  - {e}", file=sys.stderr)
    sys.exit(1)

print(f"DOC VALIDATION PASSED: {len(docs)} active docs checked, 0 errors.")
PY
