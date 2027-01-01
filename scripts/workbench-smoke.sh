#!/usr/bin/env bash
# Run with the app open on Explore > Jet engine in the official PICO emulator.
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_SERIAL=${ANDROID_SERIAL:-$(adb get-serialno)}
target=com.lennie.exploded
output=${1:-recordings/smoke}
mkdir -p "$output"
pid=$(adb shell pidof -s "$target")
act() {
    echo "Selecting $1"
    pico-cli interact act -d "$ANDROID_SERIAL" --package "$target" --text "$1" --action click --refresh never --format json |
        python3 -c 'import json,sys; result=json.load(sys.stdin); sys.exit(0 if result["tool_status"]=="SUCCESS" else str(result))'
}
capture() {
    sleep 1.5
    test "$pid" = "$(adb shell pidof -s "$target")"
    adb logcat --pid="$pid" -d -s EXPLODED/render | grep -F "model $1 loaded: $2 parts, 0 failed"
    pico-cli capture screenshot -d "$ANDROID_SERIAL" --spatial --size 1600x1000 --replace --out "$output/${3:-$1}.png"
}
capture jet_engine 28
act "Assemble"
act "Explode"
act "02 Golden Gate Bridge Follow the load path ›"
act Assemble
act "Load path"
act "Next"
act "Next"
act "Next"
capture golden_gate 9 path
act "Explore"
act "03 Computer Inside a desktop PC ›"
act "Run"
capture computer 9
act "04 Song Hear four separate tracks ›"
act "Tracks"
act "3    Bass line"
act "Play song"
capture song 20
act "Full mix"
act "Stop"
act "05 Research paper Trace a claim to its data ›"
act "Read study"
for _ in 1 2 3 4; do act "Next"; done
capture paper 24
act "Explore"
act "01 Jet engine From intake to thrust ›"
act "Diagnose"
act "Low-pressure shaft"
act "Test part"
act "Repair and run"
act "All cases"
test "$pid" = "$(adb shell pidof -s "$target")"
