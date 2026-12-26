#!/usr/bin/env bash
# Compact source file & top-level Kotlin/GLSL symbol scanner for updating docs/CODEBASE_MAP.md
# Usage: bash .agents/skills/token-efficient-dev/scripts/refresh_tree.sh
set -euo pipefail

ROOT_DIR="$(pwd)"
echo "=== SOURCE FILES ==="
find "$ROOT_DIR" -maxdepth 12 \
  -not -path '*/.git*' \
  -not -path '*/.gradle*' \
  -not -path '*/build/*' \
  -not -path '*/.idea/*' \
  \( -name '*.kt' -o -name '*.kts' -o -name '*.glsl' -o -name '*.frag' -o -name '*.vert' -o -name '*.agsl' -o -name '*.cube' -o -name '*.xml' -o -name '*.json' \) \
  | sed "s|$ROOT_DIR/||" | sort

echo ""
echo "=== KOTLIN TOP-LEVEL SYMBOLS ==="
while IFS= read -r file; do
  symbols=$(grep -E '^(sealed |data |abstract |open |internal |private )?(class|interface|object|enum class) [A-Za-z0-9_]+' "$file" 2>/dev/null | sed 's/{.*//' | tr '\n' ';' || true)
  if [ -n "$symbols" ]; then
    echo "${file#$ROOT_DIR/} => $symbols"
  fi
done < <(find "$ROOT_DIR" -maxdepth 12 -not -path '*/build/*' -not -path '*/.gradle/*' -name '*.kt' | sort)
