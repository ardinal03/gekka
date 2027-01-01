#!/usr/bin/env bash
# Module-grouped source, test & Kotlin symbol scanner for updating docs/maps/<module>.md
# Usage:
#   Full module scan:   bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh [domain|data|engine|app]
#   Diff-only scan:     bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh --changed [--since <ref>]
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)"
cd "$ROOT_DIR"

if [ "${1:-}" = "--changed" ]; then
  shift
  SINCE_REF=""
  if [ "${1:-}" = "--since" ] && [ -n "${2:-}" ]; then
    SINCE_REF="$2"
  fi
  python3 - "$ROOT_DIR" "$SINCE_REF" <<'PY'
import re
import subprocess
import sys
from collections import defaultdict
from pathlib import Path

root = Path(sys.argv[1])
since_ref = sys.argv[2]

entries = []
mode = "working-tree"
if since_ref:
    mode = f"{since_ref}..HEAD"
    cp = subprocess.run(["git", "-C", str(root), "diff", "--name-status", f"{since_ref}..HEAD"], capture_output=True, text=True, check=False)
    for line in cp.stdout.splitlines():
        parts = line.split("\t")
        if len(parts) >= 2:
            st = parts[0][0]
            path = parts[-1]
            entries.append((st, path))
else:
    cp = subprocess.run(["git", "-C", str(root), "status", "--porcelain"], capture_output=True, text=True, check=False)
    for line in cp.stdout.splitlines():
        if len(line) < 4:
            continue
        code = line[:2].strip()
        path = line[3:].strip()
        if " -> " in path:
            st = "R"
            path = path.split(" -> ", 1)[1].strip()
        elif "?" in code or "A" in code:
            st = "A"
        elif "D" in code:
            st = "D"
        else:
            st = "M"
        if path.startswith('"') and path.endswith('"'):
            path = path[1:-1]
        entries.append((st, path))

    if not entries:
        mode = "HEAD~1..HEAD"
        cp2 = subprocess.run(["git", "-C", str(root), "diff", "--name-status", "HEAD~1..HEAD"], capture_output=True, text=True, check=False)
        for line in cp2.stdout.splitlines():
            parts = line.split("\t")
            if len(parts) >= 2:
                entries.append((parts[0][0], parts[-1]))

if not entries:
    print("No changed files detected.")
    sys.exit(0)

sym_re = re.compile(r"^\s*(?:sealed |data |abstract |open |internal |private |public |value |annotation |enum )*(class|interface|object|fun)\s+([A-Za-z0-9_]+)")
groups = defaultdict(list)
tests = defaultdict(list)

for st, rel in entries:
    mod = rel.split("/", 1)[0] if "/" in rel else "root"
    if mod not in {"domain", "data", "engine", "app"}:
        mod = "other"
    if "/src/test/" in rel and rel.endswith(".kt"):
        tests[mod].append((st, rel))
        continue
    syms = []
    if st != "D" and rel.endswith(".kt"):
        fp = root / rel
        if fp.is_file():
            for ln in fp.read_text(encoding="utf-8", errors="replace").splitlines():
                m = sym_re.match(ln)
                if m and not ln.startswith(("    ", "\t")):
                    syms.append(f"{m.group(1)} {m.group(2)}")
    groups[mod].append((st, rel, syms))

print(f"Changed files ({mode}):")
for mod in ("domain", "data", "engine", "app", "other"):
    if not groups[mod] and not tests[mod]:
        continue
    label = f":{mod}" if mod != "other" else "other"
    print(f"[{label}]")
    for st, rel, syms in sorted(groups[mod], key=lambda x: x[1]):
        sym_str = f" => {'; '.join(syms[:8])}" if syms else ""
        print(f"  [{st}] {rel}{sym_str}")
    for st, rel in sorted(tests[mod], key=lambda x: x[1]):
        print(f"  [{st}] TEST {rel}")
PY
  exit 0
fi

if [ $# -gt 0 ]; then
  MODULES=("$@")
else
  MODULES=(domain data engine app)
fi

for mod in "${MODULES[@]}"; do
  if [ ! -d "$mod" ]; then
    echo "Unknown module: $mod" >&2
    exit 1
  fi
  echo "=========================================="
  echo "MODULE: :$mod"
  echo "=========================================="
  echo "--- MAIN SOURCES ---"
  while IFS= read -r file; do
    symbols=$(grep -E '^(sealed |data |abstract |open |internal |private |fun )*(class|interface|object|enum class) [A-Za-z0-9_]+' "$file" 2>/dev/null | sed 's/{.*//' | tr '\n' ';' | sed 's/;$//' || true)
    if [ -n "$symbols" ]; then
      echo "  $file => $symbols"
    else
      echo "  $file"
    fi
  done < <(find "$mod/src/main" -type f \( -name '*.kt' -o -name '*.pro' \) 2>/dev/null | sort)

  echo "--- UNIT TESTS ---"
  find "$mod/src/test" -type f -name '*.kt' 2>/dev/null | sort | sed 's/^/  /'
  echo ""
done