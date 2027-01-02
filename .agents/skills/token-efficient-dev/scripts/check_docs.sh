#!/usr/bin/env bash
# Context-Aware Documentation Validator, Budgeter, Resolver & Progress Updater for Gekka
# Usage:
#   Validate all docs (CI-safe, no git): bash .agents/skills/token-efficient-dev/scripts/check_docs.sh
#   Resolve context slices:             bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for <path1> [path2 ...]
#   Resolve for git changes:            bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --for --changed
#   Show doc byte/token budget table:   bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --budget
#   Generate 0-token doc-sync brief:    bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --brief [--since <ref>]
#   Append FIFO changelog bullet:       bash .agents/skills/token-efficient-dev/scripts/check_docs.sh --append-progress "YYYY-MM-DD|Summary"
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)"

python3 - "$ROOT_DIR" "$@" <<'PY'
import datetime
import os
import re
import subprocess
import sys
import tempfile
from pathlib import Path

root = Path(sys.argv[1]).resolve()
args = sys.argv[2:]
docs_dir = root / "docs"
agents_md = root / "AGENTS.md"

REQUIRED_KEYS = {"id", "axis", "modules", "applies_to", "depends_on", "max_lines"}
ALLOWED_ROOT_DIRS = {"horizontal", "vertical", "maps", "ops"}
EXEMPT_ROOT_DIRS = {"audit"}
ALLOWED_ROOT_FILES = {"INDEX.md"}
VALID_AXES = {"index", "horizontal", "vertical", "map", "ops"}

AGENTS_MAX_BYTES = 2800
PROGRESS_BULLET_MAX_CHARS = 280
PROGRESS_APPEND_MAX_CHARS = 260
DEFAULT_MAX_BYTES = {
    "index": 5500,
    "ops/progress": 6500,
    "ops/decisions": 11500,
    "ops": 5500,
    "vertical": 11000,
    "horizontal": 11000,
    "map": 14500,
}

NON_ANDROID_PREFIXES = ("site/", ".github/", "fastlane/", "docs/audit/")
NON_ANDROID_EXACT = {"README.md", "CHANGELOG.md", "CONTRIBUTING.md", "SECURITY.md", "LICENSE"}


def parse_frontmatter(path: Path):
    raw_bytes = path.read_bytes()
    text = raw_bytes.decode("utf-8")
    lines = text.splitlines()
    if len(lines) < 3 or lines[0].strip() != "---":
        return None, lines, len(raw_bytes), "missing opening '---' YAML frontmatter"
    end_idx = None
    for i in range(1, len(lines)):
        if lines[i].strip() == "---":
            end_idx = i
            break
    if end_idx is None:
        return None, lines, len(raw_bytes), "missing closing '---' YAML frontmatter"

    meta = {}
    current_list_key = None
    for raw in lines[1:end_idx]:
        line = raw.rstrip()
        if not line.strip() or line.strip().startswith("#"):
            continue
        if line.startswith("  - ") or line.startswith("- "):
            if current_list_key is None:
                return None, lines, len(raw_bytes), f"stray YAML list item: {line}"
            val = line.split("- ", 1)[1].strip().strip('"').strip("'")
            meta[current_list_key].append(val)
            continue
        current_list_key = None
        if ":" not in line:
            return None, lines, len(raw_bytes), f"malformed YAML line: {line}"
        k, v = line.split(":", 1)
        k = k.strip()
        v = v.strip()
        if v == "":
            meta[k] = []
            current_list_key = k
        elif v.startswith("[") and v.endswith("]"):
            inner = v[1:-1].strip()
            meta[k] = [] if not inner else [item.strip().strip('"').strip("'") for item in inner.split(",")]
        else:
            meta[k] = v.strip('"').strip("'")
    return meta, lines, len(raw_bytes), None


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


def effective_max_bytes(meta: dict) -> int:
    if "max_bytes" in meta:
        return int(meta["max_bytes"])
    doc_id = meta.get("id", "")
    axis = meta.get("axis", "ops")
    if doc_id in DEFAULT_MAX_BYTES:
        return DEFAULT_MAX_BYTES[doc_id]
    return DEFAULT_MAX_BYTES.get(axis, 11000)


def load_all_docs():
    docs = []
    errors = []
    for p in sorted(docs_dir.rglob("*.md")):
        rel_under_docs = p.relative_to(docs_dir)
        if rel_under_docs.parts and rel_under_docs.parts[0] in EXEMPT_ROOT_DIRS:
            continue
        meta, lines, nbytes, err = parse_frontmatter(p)
        rel = p.relative_to(root).as_posix()
        if err:
            errors.append(f"{rel}: {err}")
            continue
        docs.append((p, rel, meta, lines, nbytes))
    return docs, errors


def git_changed_paths(since_ref: str | None = None):
    if since_ref:
        cp = subprocess.run(
            ["git", "-C", str(root), "diff", "--name-only", f"{since_ref}..HEAD"],
            capture_output=True, text=True, check=False
        )
        paths = [line.strip() for line in cp.stdout.splitlines() if line.strip()]
        return paths, f"{since_ref}..HEAD"

    cp = subprocess.run(
        ["git", "-C", str(root), "status", "--porcelain"],
        capture_output=True, text=True, check=False
    )
    paths = []
    for line in cp.stdout.splitlines():
        if len(line) < 4:
            continue
        entry = line[3:].strip()
        if " -> " in entry:
            entry = entry.split(" -> ", 1)[1].strip()
        if entry.startswith('"') and entry.endswith('"'):
            entry = entry[1:-1]
        if entry:
            paths.append(entry)
    if paths:
        return sorted(set(paths)), "working-tree"

    cp2 = subprocess.run(
        ["git", "-C", str(root), "diff", "--name-only", "HEAD~1..HEAD"],
        capture_output=True, text=True, check=False
    )
    fallback = [line.strip() for line in cp2.stdout.splitlines() if line.strip()]
    return fallback, "HEAD~1..HEAD"


def is_non_android_path(rel_path: str) -> bool:
    p = re.sub(r"^\./+", "", rel_path.replace("\\", "/"))
    return p in NON_ANDROID_EXACT or p.startswith(NON_ANDROID_PREFIXES)


def resolve_for_targets(targets: list[str], docs):
    by_id = {meta.get("id"): (rel, meta, nbytes) for _, rel, meta, _, nbytes in docs}
    matched_ids = set()
    norm_targets = []
    for raw_t in targets:
        t = Path(raw_t)
        try:
            t_rel = t.resolve().relative_to(root).as_posix() if t.is_absolute() else re.sub(r"^\./+", "", raw_t.replace("\\", "/"))
        except ValueError:
            t_rel = re.sub(r"^\./+", "", raw_t.replace("\\", "/"))
        norm_targets.append(t_rel)
        for _, rel, meta, _, _ in docs:
            if meta.get("axis") == "index":
                continue
            for pat in meta.get("applies_to", []):
                if glob_to_regex(pat).match(t_rel):
                    matched_ids.add(meta["id"])
                    break

    dep_ids = set()
    for mid in list(matched_ids):
        _, meta, _ = by_id[mid]
        for dep in meta.get("depends_on", []):
            if dep in by_id and dep not in matched_ids:
                dep_ids.add(dep)
    return by_id, matched_ids, dep_ids, norm_targets


def fmt_size(nbytes: int) -> str:
    return f"{nbytes / 1024:.1f} KB (~{nbytes // 4} tok)"


if args and args[0] == "--for":
    raw_targets = args[1:]
    if not raw_targets:
        print("Usage: check_docs.sh --for <file-path|--changed> [path2 ...]", file=sys.stderr)
        sys.exit(2)
    docs, errors = load_all_docs()
    if errors:
        for e in errors:
            print(f"[ERR] {e}", file=sys.stderr)
        sys.exit(1)

    source_note = ""
    if raw_targets == ["--changed"]:
        targets, mode = git_changed_paths()
        if mode == "HEAD~1..HEAD":
            source_note = " (clean tree; fallback HEAD~1..HEAD)"
        if not targets:
            print("No changed paths detected.")
            sys.exit(0)
    else:
        targets = raw_targets

    by_id, matched_ids, dep_ids, norm_targets = resolve_for_targets(targets, docs)
    print(f"Context slice resolution for: {', '.join(norm_targets)}{source_note}")

    if any(p.endswith(".cube") for p in norm_targets):
        print("[WARN] LUT asset (*.cube, ~4917 L): read StartLine=1..15 header only, never full file.")

    if norm_targets and all(is_non_android_path(p) for p in norm_targets):
        print("[HINT] Non-Android path(s) — skip Android slices & Gradle; run verify.sh --docs.")

    direct_bytes = sum(by_id[did][2] for did in matched_ids)
    print(f"[LOAD NOW — Direct] ({len(matched_ids)} doc(s), {fmt_size(direct_bytes)})")
    if matched_ids:
        for did in sorted(matched_ids):
            rel, _, nb = by_id[did]
            print(f"  - {rel} [{fmt_size(nb)}]")
    else:
        print("  - (none matched — start from docs/INDEX.md if Android task)")

    if dep_ids:
        dep_bytes = sum(by_id[did][2] for did in dep_ids)
        print(f"[OPTIONAL — Cross-Layer Deps] ({len(dep_ids)} doc(s), {fmt_size(dep_bytes)}; load only if crossing layers)")
        for did in sorted(dep_ids):
            rel, _, nb = by_id[did]
            print(f"  - {rel} [{fmt_size(nb)}]")
    sys.exit(0)


if args and args[0] == "--budget":
    docs, errors = load_all_docs()
    if errors:
        for e in errors:
            print(f"[ERR] {e}", file=sys.stderr)
        sys.exit(1)

    rows = []
    if agents_md.exists():
        ab = agents_md.stat().st_size
        al = len(agents_md.read_text(encoding="utf-8").splitlines())
        rows.append(("AGENTS.md", al, "-", ab, AGENTS_MAX_BYTES, (ab / AGENTS_MAX_BYTES) * 100.0))
    for _, rel, meta, lines, nb in docs:
        mb = effective_max_bytes(meta)
        ml = meta.get("max_lines", "-")
        rows.append((rel, len(lines), str(ml), nb, mb, (nb / mb) * 100.0))

    rows.sort(key=lambda r: r[5], reverse=True)
    total_b = sum(r[3] for r in rows)
    print(f"{'File':<42} {'Lines':>9} {'Bytes':>13} {'Use%':>6} {'~Tok':>7}")
    print("-" * 81)
    for rel, l, ml, nb, mb, pct in rows:
        l_col = f"{l}/{ml}"
        b_col = f"{nb}/{mb}"
        print(f"{rel:<42} {l_col:>9} {b_col:>13} {pct:>5.1f}% {nb // 4:>7}")
    print("-" * 81)
    print(f"{'TOTAL':<42} {'':>9} {total_b:>13} {'':>6} {total_b // 4:>7}")
    sys.exit(0)


if args and args[0] == "--brief":
    since_ref = None
    if len(args) >= 3 and args[1] == "--since":
        since_ref = args[2]
    docs, errors = load_all_docs()
    if errors:
        for e in errors:
            print(f"[ERR] {e}", file=sys.stderr)
        sys.exit(1)

    targets, mode = git_changed_paths(since_ref)
    print(f"=== DOC-SYNC BRIEF ({mode}) ===")
    if since_ref:
        st = subprocess.run(["git", "-C", str(root), "diff", "--name-status", f"{since_ref}..HEAD"], capture_output=True, text=True, check=False).stdout.strip()
        ds = subprocess.run(["git", "-C", str(root), "diff", "--stat", f"{since_ref}..HEAD"], capture_output=True, text=True, check=False).stdout.strip()
    elif mode == "HEAD~1..HEAD":
        st = subprocess.run(["git", "-C", str(root), "diff", "--name-status", "HEAD~1..HEAD"], capture_output=True, text=True, check=False).stdout.strip()
        ds = subprocess.run(["git", "-C", str(root), "diff", "--stat", "HEAD~1..HEAD"], capture_output=True, text=True, check=False).stdout.strip()
    else:
        st = subprocess.run(["git", "-C", str(root), "status", "-s"], capture_output=True, text=True, check=False).stdout.strip()
        ds = subprocess.run(["git", "-C", str(root), "diff", "--stat"], capture_output=True, text=True, check=False).stdout.strip()

    print("[Changed Files]")
    print(st or "(none)")
    if ds:
        print("[Diff Stat]")
        print(ds)

    rt_cmd = ["bash", str(root / ".agents/skills/token-efficient-dev/scripts/refresh_tree.sh"), "--changed"]
    if since_ref:
        rt_cmd.extend(["--since", since_ref])
    rt = subprocess.run(rt_cmd, capture_output=True, text=True, check=False)
    if rt.stdout.strip():
        print("[Module Symbols]")
        print(rt.stdout.strip())

    by_id, matched_ids, _, _ = resolve_for_targets(targets, docs)
    print("[Direct Docs & Remaining Byte Headroom]")
    for did in sorted(matched_ids):
        rel, meta, nb = by_id[did]
        mb = effective_max_bytes(meta)
        print(f"  - {rel}: {nb}/{mb} B (headroom {mb - nb} B)")
    for ops_id in ("ops/progress", "ops/decisions"):
        if ops_id in by_id and ops_id not in matched_ids:
            rel, meta, nb = by_id[ops_id]
            mb = effective_max_bytes(meta)
            print(f"  - {rel}: {nb}/{mb} B (headroom {mb - nb} B)")

    print("[Flash Subagent Prompt (use only if context heavy or >=2 prose slices need sync)]")
    print("  TypeName=self Model=flash Role='Docs Sync Writer': Update only the direct docs above from this brief, keep FIFO<=10 & <=260ch/bullet via check_docs.sh --append-progress, then run check_docs.sh.")
    sys.exit(0)


if args and args[0] == "--append-progress":
    if len(args) < 2 or not args[1].strip():
        print("Usage: check_docs.sh --append-progress \"[YYYY-MM-DD|]<summary>\"", file=sys.stderr)
        sys.exit(2)
    raw_arg = args[1].strip()
    if "|" in raw_arg and re.match(r"^\d{4}-\d{2}-\d{2}\|", raw_arg):
        entry_date, body = raw_arg.split("|", 1)
    else:
        entry_date = datetime.date.today().isoformat()
        body = raw_arg
    body = body.strip()
    body = re.sub(r"^-+\s*", "", body)
    body = re.sub(r"^\*\*\d{4}-\d{2}-\d{2}\*\*:\s*", "", body)
    bullet = f"- **{entry_date}**: {body}"

    if len(bullet) > PROGRESS_APPEND_MAX_CHARS:
        print(
            f"[ERR] Bullet too long ({len(bullet)} > {PROGRESS_APPEND_MAX_CHARS} chars). Shorten before appending.",
            file=sys.stderr,
        )
        sys.exit(1)

    progress_path = docs_dir / "ops" / "PROGRESS.md"
    if not progress_path.exists():
        print(f"[ERR] Missing {progress_path}", file=sys.stderr)
        sys.exit(1)

    lines = progress_path.read_text(encoding="utf-8").splitlines()
    out_lines = []
    i = 0
    found_header = False
    while i < len(lines):
        line = lines[i]
        if line.startswith("- **Last Updated**:"):
            out_lines.append(f"- **Last Updated**: {entry_date}")
            i += 1
            continue
        if line.startswith("## Recent Changelog"):
            found_header = True
            out_lines.append(line)
            i += 1
            existing = []
            while i < len(lines) and not lines[i].startswith("## "):
                if lines[i].lstrip().startswith("- "):
                    existing.append(lines[i])
                i += 1
            if existing and existing[0].strip() == bullet.strip():
                print("[OK] Identical changelog bullet already at top of PROGRESS.md (idempotent skip).")
                sys.exit(0)
            if any(b.strip() == bullet.strip() for b in existing):
                print("[OK] Identical changelog bullet already present in PROGRESS.md (idempotent skip).")
                sys.exit(0)
            merged = [bullet] + existing
            pruned = merged[:10]
            out_lines.extend(pruned)
            continue
        out_lines.append(line)
        i += 1

    if not found_header:
        print("[ERR] Could not find '## Recent Changelog' in docs/ops/PROGRESS.md", file=sys.stderr)
        sys.exit(1)

    new_text = "\n".join(out_lines) + "\n"
    fd, tmp_name = tempfile.mkstemp(dir=str(progress_path.parent), prefix=".PROGRESS.", suffix=".tmp")
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            f.write(new_text)
        os.replace(tmp_name, progress_path)
    except Exception:
        if os.path.exists(tmp_name):
            os.unlink(tmp_name)
        raise
    print(f"[OK] Prepended bullet to docs/ops/PROGRESS.md ({len(bullet)} chars, FIFO kept <=10).")
    sys.exit(0)


if args:
    print(f"Unknown option: {' '.join(args)}", file=sys.stderr)
    sys.exit(2)

# Default Validation mode (CI-safe: NO git invocations)
errors = []

if agents_md.exists():
    ab = agents_md.stat().st_size
    if ab > AGENTS_MAX_BYTES:
        errors.append(f"AGENTS.md: exceeds byte budget ({ab} > {AGENTS_MAX_BYTES} B)")
else:
    errors.append("AGENTS.md: missing at repository root")

for entry in sorted(docs_dir.iterdir()):
    if entry.is_dir():
        if entry.name not in (ALLOWED_ROOT_DIRS | EXEMPT_ROOT_DIRS):
            errors.append(f"docs/{entry.name}/: disallowed directory in docs/ (allowed: {sorted(ALLOWED_ROOT_DIRS | EXEMPT_ROOT_DIRS)})")
    else:
        if entry.name not in ALLOWED_ROOT_FILES:
            errors.append(f"docs/{entry.name}: stray file in docs/ root (only INDEX.md allowed)")

docs, parse_errs = load_all_docs()
errors.extend(parse_errs)

id_to_rel = {}
for p, rel, meta, lines, nbytes in docs:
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

    try:
        max_bytes = effective_max_bytes(meta)
        if nbytes > max_bytes:
            errors.append(f"{rel}: exceeds max_bytes budget ({nbytes} > {max_bytes} B)")
    except ValueError:
        errors.append(f"{rel}: max_bytes '{meta.get('max_bytes')}' is not an integer")

    link_re = re.compile(r"\[[^\]]+\]\((\.\.?/[^)#]+)(?:#[^)]*)?\)")
    for idx, line in enumerate(lines, start=1):
        for match in link_re.finditer(line):
            target = (p.parent / match.group(1)).resolve()
            if not target.exists():
                errors.append(f"{rel}:{idx}: broken link '{match.group(1)}'")

for _, rel, meta, _, _ in docs:
    for dep in meta.get("depends_on", []):
        if dep not in id_to_rel:
            errors.append(f"{rel}: unknown depends_on id '{dep}'")

progress_path = docs_dir / "ops" / "PROGRESS.md"
if progress_path.exists():
    in_changelog = False
    bullets = 0
    for idx, line in enumerate(progress_path.read_text(encoding="utf-8").splitlines(), start=1):
        if line.startswith("## Recent Changelog"):
            in_changelog = True
            continue
        if in_changelog and line.startswith("## "):
            break
        if in_changelog and line.lstrip().startswith("- "):
            bullets += 1
            if len(line) > PROGRESS_BULLET_MAX_CHARS:
                errors.append(
                    f"docs/ops/PROGRESS.md:{idx}: changelog bullet too long ({len(line)} > {PROGRESS_BULLET_MAX_CHARS} chars)"
                )
    if bullets > 10:
        errors.append(f"docs/ops/PROGRESS.md: changelog exceeds FIFO cap ({bullets} > 10 entries)")

if errors:
    print(f"DOC VALIDATION FAILED ({len(errors)} issue(s)):", file=sys.stderr)
    for e in errors:
        print(f"  - {e}", file=sys.stderr)
    sys.exit(1)

print(f"DOC VALIDATION PASSED: {len(docs)} active docs + AGENTS.md checked, 0 errors.")
PY