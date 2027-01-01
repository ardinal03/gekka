#!/usr/bin/env bash
# Token-Efficient Verification Runner for Gekka
# Usage:
#   verify.sh --changed   (smart route: docs/site -> check_docs; Android modules -> affected tests; root Gradle -> --full)
#   verify.sh --full      (4-module tests + 3-module lintDebug + SARIF 0-warning gate + Kotlin warning scan + check_docs)
#   verify.sh --docs      (check_docs.sh only)
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)"
cd "$ROOT_DIR"

MODE="${1:---changed}"
LOG_FILE="/tmp/gekka-verify.log"
CHECK_DOCS="$ROOT_DIR/.agents/skills/token-efficient-dev/scripts/check_docs.sh"

case "$MODE" in
  --changed|--full|--docs) ;;
  *)
    echo "Usage: verify.sh [--changed|--full|--docs]" >&2
    exit 2
    ;;
esac

if [ "$MODE" = "--docs" ]; then
  bash "$CHECK_DOCS"
  exit $?
fi

detect_java_home() {
  if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    echo "$JAVA_HOME"
    return
  fi
  if [ -x "/home/ardinal03/.jdks/jbr-21.0.13.1/bin/java" ]; then
    echo "/home/ardinal03/.jdks/jbr-21.0.13.1"
    return
  fi
  local jbin
  jbin="$(command -v java || true)"
  if [ -n "$jbin" ]; then
    dirname "$(dirname "$(readlink -f "$jbin")")"
    return
  fi
  echo ""
}

run_full_verify() {
  local jh
  jh="$(detect_java_home)"
  if [ -z "$jh" ]; then
    echo "[ERR] JAVA_HOME not found and no java binary on PATH." >&2
    exit 1
  fi
  local tasks=(
    :domain:test
    :data:testDebugUnitTest
    :engine:testDebugUnitTest
    :app:testDebugUnitTest
    :data:lintDebug
    :engine:lintDebug
    :app:lintDebug
  )
  if ! JAVA_HOME="$jh" ./gradlew "${tasks[@]}" --console=plain >"$LOG_FILE" 2>&1; then
    echo "[FAIL] Gradle full verification failed. Relevant diagnostics (full log: $LOG_FILE):" >&2
    grep -E "(^e: |FAILURE:|What went wrong:|Execution failed for task|FAILED$)" "$LOG_FILE" | head -n 40 >&2 || tail -n 35 "$LOG_FILE" >&2
    exit 1
  fi

  # Kotlin compiler warning gate
  local kt_warns
  kt_warns="$(grep -E '^w: ' "$LOG_FILE" || true)"
  if [ -n "$kt_warns" ]; then
    echo "[FAIL] Kotlin compiler warnings detected (ZERO_COMPILER_WARNINGS required; log: $LOG_FILE):" >&2
    echo "$kt_warns" | head -n 25 >&2
    exit 1
  fi

  # SARIF 0-warning gate across all 3 Android modules
  python3 - "$ROOT_DIR" <<'PY'
import json
import sys
from pathlib import Path

root = Path(sys.argv[1])
sarifs = [
    ("data", root / "data/build/reports/lint-results-debug.sarif"),
    ("engine", root / "engine/build/reports/lint-results-debug.sarif"),
    ("app", root / "app/build/reports/lint-results-debug.sarif"),
]
findings = []
for mod, path in sarifs:
    if not path.is_file():
        print(f"[FAIL] Missing SARIF report for :{mod}: {path}", file=sys.stderr)
        sys.exit(1)
    data = json.loads(path.read_text(encoding="utf-8"))
    for run in data.get("runs", []):
        for res in run.get("results", []):
            rule = res.get("ruleId", "unknown")
            msg = res.get("message", {}).get("text", "").replace("\n", " ")[:120]
            locs = res.get("locations", [])
            loc_str = ""
            if locs:
                pl = locs[0].get("physicalLocation", {})
                uri = pl.get("artifactLocation", {}).get("uri", "")
                line = pl.get("region", {}).get("startLine", "?")
                loc_str = f" @ {uri}:{line}"
            findings.append(f":{mod} [{rule}]{loc_str}: {msg}")

if findings:
    print(f"[FAIL] SARIF lint gate failed ({len(findings)} issue(s), 0 allowed):", file=sys.stderr)
    for f in findings[:25]:
        print(f"  - {f}", file=sys.stderr)
    sys.exit(1)
PY

  local doc_out
  doc_out="$(bash "$CHECK_DOCS")"
  echo "VERIFY PASS (--full): 4-module unit tests GREEN | 0 Kotlin warnings | 0 SARIF lint findings (data/engine/app)"
  echo "$doc_out"
}

if [ "$MODE" = "--full" ]; then
  run_full_verify
  exit 0
fi

# --changed routing
ROUTE_INFO="$(python3 - "$ROOT_DIR" <<'PY'
import subprocess
import sys
from pathlib import Path

root = Path(sys.argv[1])
cp = subprocess.run(["git", "-C", str(root), "status", "--porcelain"], capture_output=True, text=True, check=False)
paths = []
source = "working-tree"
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

if not paths:
    source = "HEAD~1..HEAD"
    cp2 = subprocess.run(["git", "-C", str(root), "diff", "--name-only", "HEAD~1..HEAD"], capture_output=True, text=True, check=False)
    paths = [l.strip() for l in cp2.stdout.splitlines() if l.strip()]

if not paths:
    print("EMPTY|" + source)
    sys.exit(0)

root_gradle = {"build.gradle.kts", "settings.gradle.kts", "gradle.properties"}
if any(p in root_gradle or p.startswith("gradle/") for p in paths):
    print("ESCALATE|" + source)
    sys.exit(0)

tasks = set()
non_android = True
for p in paths:
    if p.startswith("domain/"):
        non_android = False
        tasks.update([":domain:test", ":data:testDebugUnitTest", ":engine:testDebugUnitTest", ":app:testDebugUnitTest"])
    elif p.startswith("data/"):
        non_android = False
        tasks.update([":data:testDebugUnitTest", ":app:testDebugUnitTest"])
    elif p.startswith("engine/"):
        non_android = False
        tasks.update([":engine:testDebugUnitTest", ":app:testDebugUnitTest"])
    elif p.startswith("app/"):
        non_android = False
        tasks.add(":app:testDebugUnitTest")
    elif p.startswith(("docs/", ".agents/", "site/", ".github/", "fastlane/")) or p.endswith(".md") or p == "LICENSE":
        continue
    else:
        non_android = False

if non_android:
    print("DOCS_ONLY|" + source)
elif not tasks:
    print("ESCALATE|" + source)
else:
    ordered = [t for t in (":domain:test", ":data:testDebugUnitTest", ":engine:testDebugUnitTest", ":app:testDebugUnitTest") if t in tasks]
    print("TASKS|" + source + "|" + " ".join(ordered))
PY
)"

IFS='|' read -r ACTION SOURCE TASK_STR <<< "$ROUTE_INFO"
if [ "$SOURCE" = "HEAD~1..HEAD" ]; then
  echo "[verify] Clean tree; checking HEAD~1..HEAD"
fi

case "$ACTION" in
  EMPTY)
    echo "[verify] No changed files detected; running check_docs.sh only."
    bash "$CHECK_DOCS"
    ;;
  DOCS_ONLY)
    echo "[verify] Non-Android/docs-only changes detected; skipping Gradle."
    bash "$CHECK_DOCS"
    ;;
  ESCALATE)
    echo "[verify] Root build/unclassified file changed; escalating to --full."
    run_full_verify
    ;;
  TASKS)
    JH="$(detect_java_home)"
    if [ -z "$JH" ]; then
      echo "[ERR] JAVA_HOME not found and no java binary on PATH." >&2
      exit 1
    fi
    read -r -a TASK_ARR <<< "$TASK_STR"
    if ! JAVA_HOME="$JH" ./gradlew "${TASK_ARR[@]}" --console=plain >"$LOG_FILE" 2>&1; then
      echo "[FAIL] Gradle --changed tasks failed (${TASK_STR}). Log: $LOG_FILE" >&2
      grep -E "(^e: |FAILURE:|What went wrong:|Execution failed for task|FAILED$)" "$LOG_FILE" | head -n 40 >&2 || tail -n 35 "$LOG_FILE" >&2
      exit 1
    fi
    KT_WARNS="$(grep -E '^w: ' "$LOG_FILE" || true)"
    if [ -n "$KT_WARNS" ]; then
      echo "[FAIL] Kotlin compiler warnings detected (log: $LOG_FILE):" >&2
      echo "$KT_WARNS" | head -n 25 >&2
      exit 1
    fi
    DOC_OUT="$(bash "$CHECK_DOCS")"
    echo "VERIFY PASS (--changed): ${TASK_STR} GREEN | 0 Kotlin warnings (run --full for SARIF lint gate)"
    echo "$DOC_OUT"
    ;;
esac