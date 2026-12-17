#!/usr/bin/env bash
# Release pipeline that runs without Claude:
#   1. all quality gates          2. release APK          3. install on the chosen PICO emulator
#   4. launch + logcat smoke test 5. optional screen recording   6. SHA-256 + GitHub release
#
#   scripts/ship.sh --publish        full run, creates GitHub release v<versionName>
#   scripts/ship.sh --no-release     everything except the GitHub release
#   scripts/ship.sh --record 30      also record 30 s of the emulator to recordings/
#
# Prerequisites: a running PICO emulator visible to adb (start it from the PICO Emulator app or
# `pico-cli emulator --help`), Android SDK platform-tools on PATH, and for releases the GitHub CLI
# (gh auth login) plus signing settings in local.properties (exploded.keystore, ...).
set -euo pipefail
cd "$(dirname "$0")/.."
RELEASE=0; RECORD=0
while [[ $# -gt 0 ]]; do
  case "$1" in
    --publish) RELEASE=1 ;;
    --no-release) RELEASE=0 ;;
    --record) RECORD="${2:?seconds}"; shift ;;
    *) echo "unknown option $1"; exit 2 ;;
  esac
  shift
done
PKG=com.lennie.exploded
ACTIVITY=$PKG/.platform.LaunchActivity
VERSION=$(grep -oE 'versionName = "[^"]+"' app/build.gradle.kts | cut -d'"' -f2)
step() { printf '\n==> %s\n' "$*"; }
die() { echo "FAILED: $*" >&2; exit 1; }

step "Preflight"
command -v adb >/dev/null || die "adb not on PATH (Android SDK platform-tools)"
[[ $RELEASE -eq 0 ]] || command -v gh >/dev/null || die "gh not installed (needed for the GitHub release)"
grep -q '^exploded.proxyUrl=https://' local.properties 2>/dev/null || echo "warning: exploded.proxyUrl not set; this build will be Library-only"
DEVICE=${ANDROID_SERIAL:-$(adb get-serialno)}
[[ -n "$DEVICE" ]] || die "no emulator/device online in 'adb devices'"
echo "device: $DEVICE  version: $VERSION"

step "Quality gates"
scripts/check.sh

step "Release build"
./gradlew --no-daemon -q :app:assembleRelease
APK=$(ls app/build/outputs/apk/release/*.apk | grep -v unaligned | head -1)
[[ -f "$APK" ]] || die "no release APK produced"
if [[ "$APK" == *unsigned* && $RELEASE -eq 0 ]]; then
  echo "note: no release keystore yet; smoke-testing the debug build instead"
  ./gradlew --no-daemon -q :app:assembleDebug
  APK=app/build/outputs/apk/debug/app-debug.apk
elif [[ "$APK" == *unsigned* ]]; then
  die "release APK is unsigned (it won't install). Create a keystore once, keep it out of git, and add it to local.properties:
  keytool -genkeypair -v -keystore ~/exploded-release.jks -alias exploded -keyalg RSA -keysize 4096 -validity 10000
  exploded.keystore=/absolute/path/exploded-release.jks
  exploded.keystorePassword=...   exploded.keyAlias=exploded   exploded.keyPassword=..."
fi

step "Install while preserving app data"
adb -s "$DEVICE" install -r "$APK" | tail -1 | grep -q Success || die "install failed"

step "Launch and smoke test (logcat markers)"
adb -s "$DEVICE" shell am force-stop "$PKG"
if [[ "$RECORD" != 0 ]]; then
  mkdir -p recordings
  adb -s "$DEVICE" shell screenrecord --time-limit "$RECORD" /sdcard/exploded_demo.mp4 &
  REC_PID=$!
fi
adb -s "$DEVICE" shell am start -n "$ACTIVITY" >/dev/null
PID=""
for _ in $(seq 1 30); do
  PID=$(adb -s "$DEVICE" shell pidof -s "$PKG" || true)
  [[ -n "$PID" ]] && break
  sleep 1
done
[[ -n "$PID" ]] || die "App process did not start"
ok=0
for _ in $(seq 1 60); do
  if adb -s "$DEVICE" logcat --pid="$PID" -d -s 'EXPLODED/render:I' | grep -q 'model jet_engine loaded: .*, 0 failed'; then ok=1; break; fi
  sleep 1
done
adb -s "$DEVICE" logcat --pid="$PID" -d | grep -E 'EXPLODED/' | tail -20
[[ $ok -eq 1 ]] || die "jet engine never finished loading (see logcat above)"
adb -s "$DEVICE" logcat --pid="$PID" -d -s 'EXPLODED/app:I' | grep -q 'curated models available: 24' || die "curated seeding did not report 24 models"
if adb -s "$DEVICE" logcat --pid="$PID" -d | grep -qE "FATAL EXCEPTION.*|AndroidRuntime.*$PKG"; then die "crash in logcat"; fi
echo "smoke test passed"
if [[ "$RECORD" != 0 ]]; then
  wait "$REC_PID" || true
  adb -s "$DEVICE" pull /sdcard/exploded_demo.mp4 "recordings/exploded_${VERSION}_$(date +%Y%m%d_%H%M%S).mp4"
fi

step "Checksum"
SHA=$(shasum -a 256 "$APK" 2>/dev/null || sha256sum "$APK")
echo "$SHA" | tee "$APK.sha256"

if [[ $RELEASE -eq 1 ]]; then
  step "GitHub release v$VERSION"
  cp "$APK" "exploded-$VERSION.apk"
  echo "${SHA%% *}  exploded-$VERSION.apk" > "exploded-$VERSION.apk.sha256"
  gh release create "v$VERSION" "exploded-$VERSION.apk" "exploded-$VERSION.apk.sha256" \
    --title "EXPLODED $VERSION" --notes "PICO Space Program submission build. SHA-256: ${SHA%% *}"
  rm -f "exploded-$VERSION.apk" "exploded-$VERSION.apk.sha256"
  echo "Do not modify this release until winners are announced (about Feb 25, 2027)."
fi
printf '\nShip complete.\n'
