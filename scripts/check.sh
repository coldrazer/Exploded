#!/usr/bin/env bash
# Every quality gate in one command. Exits non-zero on the first failing gate.
#   scripts/check.sh            all gates
#   scripts/check.sh --fast     skip Android lint and the APK build
set -euo pipefail
cd "$(dirname "$0")/.."
FAST=0; [[ "${1:-}" == "--fast" ]] && FAST=1

step() { printf '\n==> %s\n' "$*"; }

step "Shared fixtures and curated models are up to date"
# Generators clear their output directories. Only run them against temporary paths in checks.
scratch=$(mktemp -d)
trap 'rm -rf "$scratch"' EXIT
mkdir -p "$scratch/scripts"
cp scripts/{gen_curated,gen_fixtures,exhibits}.py "$scratch/scripts/"
python3 "$scratch/scripts/gen_fixtures.py" >/dev/null
python3 "$scratch/scripts/gen_curated.py" >/dev/null
diff -ru schema/fixtures "$scratch/schema/fixtures"
diff -ru app/src/main/assets/curated "$scratch/app/src/main/assets/curated"

step "Eval pipeline self-test (offline, fake proxy)"
python3 scripts/eval.py --selftest

step "Proxy: typecheck and tests"
( cd proxy && [[ -d node_modules ]] || npm ci --no-audit --no-fund ) >/dev/null
( cd proxy && npm run --silent typecheck && npm test --silent )

GRADLE_TASKS=(ktlintCheck :domain:test :app:testDebugUnitTest :app:assembleDebugAndroidTest)
[[ $FAST -eq 0 ]] && GRADLE_TASKS+=(:app:lintDebug :app:assembleDebug)
step "Gradle: ${GRADLE_TASKS[*]}"
./gradlew --no-daemon -q "${GRADLE_TASKS[@]}"

step "No TODO/FIXME/HACK or force-unwraps in shipped code"
if grep -rnIE --include='*.kt' --include='*.ts' --include='*.xml' 'TODO|FIXME|HACK' app/src/main domain/src/main proxy/src; then echo "found markers"; exit 1; fi
if grep -rnI --include='*.kt' '!!' app/src/main domain/src/main; then echo "found !!"; exit 1; fi

step "No secrets in source or build config"
if grep -rnIE 'sk-ant-[A-Za-z0-9_-]{10,}' --exclude-dir=node_modules --exclude-dir=build --exclude-dir=.gradle --exclude-dir=.git app domain proxy scripts ; then echo "found an API key"; exit 1; fi

printf '\nAll gates passed.\n'
