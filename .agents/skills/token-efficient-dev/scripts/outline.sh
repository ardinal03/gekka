#!/usr/bin/env bash
# Lightweight Declaration & Line-Range Outliner for Gekka (.kt, .js, .css)
# Usage:
#   Outline by path or basename: bash .agents/skills/token-efficient-dev/scripts/outline.sh <file-or-basename>
#   Find symbol/pattern ranges:  bash .agents/skills/token-efficient-dev/scripts/outline.sh --find <pattern> [scope]
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)"

python3 - "$ROOT_DIR" "$@" <<'PY'
import re
import sys
from pathlib import Path

root = Path(sys.argv[1]).resolve()
args = sys.argv[2:]
SEARCH_ROOTS = ("domain", "data", "engine", "app", "site")
SUPPORTED_EXTS = {".kt", ".js", ".css"}


def resolve_target(spec: str) -> Path:
    p = Path(spec)
    if p.is_file():
        return p.resolve()
    rel_p = (root / spec)
    if rel_p.is_file():
        return rel_p.resolve()

    matches = []
    for base in SEARCH_ROOTS:
        d = root / base
        if not d.exists():
            continue
        for f in d.rglob(spec):
            if "build" in f.parts or not f.is_file():
                continue
            matches.append(f.resolve())
    if len(matches) == 1:
        return matches[0]
    if len(matches) > 1:
        print(f"Ambiguous basename '{spec}'; matches:", file=sys.stderr)
        for m in sorted(matches):
            print(f"  - {m.relative_to(root).as_posix()}", file=sys.stderr)
        sys.exit(2)
    print(f"File not found: {spec}", file=sys.stderr)
    sys.exit(1)


def tokenize_lines(text: str, ext: str):
    """Return per-line (depth_at_start, depth_at_end, code_only_text, raw_line)."""
    lines = text.splitlines()
    n = len(lines)
    out = []
    depth = 0
    in_block_comment = False
    in_raw_str = False

    for line in lines:
        depth_start = depth
        code_chars = []
        i = 0
        m = len(line)
        in_str = None  # '"' or "'"
        while i < m:
            ch = line[i]
            nxt = line[i + 1] if i + 1 < m else ""
            tri = line[i:i + 3]

            if in_block_comment:
                if ch == "*" and nxt == "/":
                    in_block_comment = False
                    i += 2
                else:
                    i += 1
                continue

            if in_raw_str:
                if ext == ".kt" and tri == '"""':
                    in_raw_str = False
                    i += 3
                else:
                    i += 1
                continue

            if in_str is not None:
                if ch == "\\" and i + 1 < m:
                    i += 2
                    continue
                if ch == in_str:
                    in_str = None
                i += 1
                continue

            # Not inside any comment/string
            if ext in {".kt", ".js"} and ch == "/" and nxt == "/":
                break
            if ch == "/" and nxt == "*":
                in_block_comment = True
                i += 2
                continue
            if ext == ".kt" and tri == '"""':
                in_raw_str = True
                i += 3
                continue
            if ch in ('"', "'"):
                in_str = ch
                i += 1
                continue

            if ch == "{":
                depth += 1
            elif ch == "}":
                depth = max(0, depth - 1)
            code_chars.append(ch)
            i += 1

        out.append((depth_start, depth, "".join(code_chars), line))
    return out


def block_end_line(tokenized, start_idx: int, base_depth: int, ext: str) -> int:
    """Find end line (1-indexed) for a declaration starting at start_idx."""
    n = len(tokenized)
    # Check if opening brace appears on start line or within next few header lines
    opened = False
    target_depth = base_depth + 1
    for idx in range(start_idx, n):
        ds, de, code, _ = tokenized[idx]
        if "{" in code:
            opened = True
        if opened:
            if de <= base_depth and idx >= start_idx:
                return idx + 1
        else:
            # Kotlin expression-body or single-line property/interface signature
            stripped = code.strip()
            if idx > start_idx and (ds <= base_depth) and not stripped.startswith((".", "?", ":", ")", "where")):
                # Previous line ended the expression/signature
                if idx - 1 == start_idx or tokenized[idx - 1][2].strip().endswith((")", ",", "=")) is False:
                    return idx
            if ext == ".kt" and idx == start_idx and ("=" in code and "{" not in code):
                # Check if next line continues expression
                if idx + 1 < n:
                    nxt_c = tokenized[idx + 1][2].strip()
                    if not nxt_c or nxt_c.startswith(("fun ", "val ", "var ", "override ", "private ", "internal ", "class ", "object ", "interface ", "}", "@")):
                        return idx + 1
                else:
                    return idx + 1
            if idx - start_idx > 12 and not opened:
                return idx + 1
    return n


KT_DECL_RE = re.compile(
    r"^\s*(?:(?:public|private|protected|internal|open|abstract|final|sealed|data|value|inline|noinline|crossinline|override|suspend|tailrec|operator|infix|external|const|lateinit|annotation|enum|inner)\s+)*"
    r"(class|interface|object|fun|val|var)\b(.*)$"
)
JS_DECL_RE = re.compile(
    r"^\s*(?:export\s+(?:default\s+)?)?(?:async\s+)?(?:(class|function)\s+([A-Za-z0-9_$]+)|(?:const|let|var)\s+([A-Za-z0-9_$]+)\s*=\s*(?:async\s*)?(?:\([^)]*\)|[A-Za-z0-9_$]+)\s*=>|(?:const|let|var)\s+([A-Za-z0-9_$]+)\s*=\s*function)"
)
CSS_BANNER_RE = re.compile(r"^\s*/\*\s*(?:===|---|\*\*\*)\s*(.+?)\s*(?:===|---|\*\*\*)?\s*\*/")


def extract_outline(path: Path):
    ext = path.suffix.lower()
    text = path.read_text(encoding="utf-8", errors="replace")
    tokenized = tokenize_lines(text, ext)
    items = []

    if ext == ".kt":
        for idx, (ds, de, code, raw) in enumerate(tokenized):
            if ds not in (0, 1):
                continue
            s = code.strip()
            if not s or s.startswith(("import ", "package ", "//", "@")):
                continue
            m = KT_DECL_RE.match(s)
            if not m:
                continue
            kind, rest = m.group(1), m.group(2).strip()
            if kind in ("val", "var") and ds == 1:
                # Keep important state/flow properties, skip trivial private backing fields unless StateFlow/SharedFlow
                if "StateFlow" not in raw and "SharedFlow" not in raw and "by " not in raw and ds == 1 and s.startswith("private "):
                    continue
            end_l = block_end_line(tokenized, idx, ds, ext)
            sig = re.sub(r"\s*\{.*$", "", raw.strip())
            if len(sig) > 100:
                sig = sig[:97] + "..."
            indent = "  " if ds == 1 else ""
            items.append((idx + 1, end_l, f"{indent}{sig}"))
    elif ext == ".js":
        for idx, (ds, de, code, raw) in enumerate(tokenized):
            if ds not in (0, 1):
                continue
            s = code.strip()
            if not s:
                continue
            if JS_DECL_RE.match(s):
                end_l = block_end_line(tokenized, idx, ds, ext)
                sig = re.sub(r"\s*\{.*$", "", raw.strip())[:100]
                indent = "  " if ds == 1 else ""
                items.append((idx + 1, end_l, f"{indent}{sig}"))
    elif ext == ".css":
        for idx, (ds, de, code, raw) in enumerate(tokenized):
            bm = CSS_BANNER_RE.match(raw)
            if bm:
                items.append((idx + 1, idx + 1, f"/* {bm.group(1)} */"))
                continue
            if ds == 0 and "{" in code:
                sel = code.split("{", 1)[0].strip()
                if sel:
                    end_l = block_end_line(tokenized, idx, 0, ext)
                    items.append((idx + 1, end_l, sel[:100]))
    return len(tokenized), items


if not args:
    print("Usage: outline.sh <file-or-basename> | --find <pattern> [scope]", file=sys.stderr)
    sys.exit(2)

if args[0] == "--find":
    if len(args) < 2:
        print("Usage: outline.sh --find <pattern> [scope]", file=sys.stderr)
        sys.exit(2)
    pat = re.compile(args[1])
    scope_dirs = [root / args[2]] if len(args) >= 3 else [root / d for d in SEARCH_ROOTS]
    hits = 0
    for sdir in scope_dirs:
        if sdir.is_file():
            files = [sdir]
        elif sdir.exists():
            files = sorted(f for f in sdir.rglob("*") if f.is_file() and f.suffix.lower() in SUPPORTED_EXTS and "build" not in f.parts)
        else:
            continue
        for fp in files:
            rel = fp.relative_to(root).as_posix()
            total, items = extract_outline(fp)
            matched_ranges = set()
            for sl, el, sig in items:
                if pat.search(sig):
                    print(f"{rel}:L{sl}-L{el}  {sig.strip()}")
                    matched_ranges.add((sl, el))
                    hits += 1
            if not matched_ranges:
                for idx, line in enumerate(fp.read_text(encoding="utf-8", errors="replace").splitlines(), start=1):
                    if pat.search(line):
                        enclosing = next(((sl, el, sig) for sl, el, sig in items if sl <= idx <= el), None)
                        if enclosing and (enclosing[0], enclosing[1]) not in matched_ranges:
                            sl, el, sig = enclosing
                            matched_ranges.add((sl, el))
                            print(f"{rel}:L{sl}-L{el}  (match @L{idx}) {sig.strip()}")
                            hits += 1
                        elif not enclosing:
                            print(f"{rel}:L{idx}-L{idx}  {line.strip()[:95]}")
                            hits += 1
    if hits == 0:
        print(f"No matches for '{args[1]}'.")
    sys.exit(0)

target = resolve_target(args[0])
if target.suffix.lower() not in SUPPORTED_EXTS:
    print(f"Unsupported extension '{target.suffix}' (supported: .kt, .js, .css)", file=sys.stderr)
    sys.exit(2)

total_lines, items = extract_outline(target)
rel = target.relative_to(root).as_posix()
print(f"{rel} ({total_lines} lines, {len(items)} top-level/member declarations):")
for sl, el, sig in items:
    rng = f"L{sl}-L{el}"
    print(f"  {rng:<13} {sig}")
PY