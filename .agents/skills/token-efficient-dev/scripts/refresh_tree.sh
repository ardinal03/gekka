#!/usr/bin/env bash
# Module-grouped source, test & Kotlin symbol scanner for updating docs/maps/<module>.md
# Usage: bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh [domain|data|engine|app]
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)"
cd "$ROOT_DIR"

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
