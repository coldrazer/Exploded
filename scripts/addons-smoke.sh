#!/usr/bin/env bash
# Use a fresh offline debug launch, with the jet selected. Never overwrite a user's tray or award a badge.
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_SERIAL=${ANDROID_SERIAL:-$(adb get-serialno)}
[[ $ANDROID_SERIAL == emulator-* ]] || { echo "Set ANDROID_SERIAL to a PICO emulator" >&2; exit 1; }
export ADB_SERIAL="$ANDROID_SERIAL" PICO_CLI_DEVICE="$ANDROID_SERIAL"
target=com.lennie.exploded
pid=$(adb shell pidof -s "$target")
output=${1:-recordings/addons}
mkdir -p "$output"
act() {
    echo "Selecting $1"
    pico-cli interact act -d "$ANDROID_SERIAL" --package "$target" --text "$1" --action click --refresh never --format json |
        python3 -c 'import json,sys; result=json.load(sys.stdin); sys.exit(0 if result["tool_status"]=="SUCCESS" else str(result))'
}
capture() {
    sleep 1
    test "$pid" = "$(adb shell pidof -s "$target")"
    local latest
    latest=$(adb logcat --pid="$pid" -d -s EXPLODED/render -v raw | grep ' loaded:' | tail -1)
    echo "$latest"
    [[ $latest == "model $2"* && $latest == *", 0 failed" ]] || exit 1
    pico-cli capture screenshot -d "$ANDROID_SERIAL" --spatial --size 1600x1000 --replace --out "$output/$1.png"
}
act Tools
act "Assembly physics"
act Assemble
capture physics jet_engine
act "Assembly physics"
act Explode
act Thermal
capture field jet_engine
act Thermal
act "Failure simulator"
act Advance
act Advance
capture fault jet_engine
act "Restore system"
act "Time control"
act Reverse
act Freeze
act "Mark A"
act "+ frame"
act "Mark B"
act A
capture time jet_engine
act "Exit time control"
act Instructor
act Function
capture instructor jet_engine
act "Close instructor"
act "Parts tray"
act "Sort all"
capture tray jet_engine
act Reset
act Parts
act "Explore Fan Inside"
act Measure
capture gauge detail/jet_engine_fan
act "Exit measure"
act "Inspection lens"
act Turn
capture lens detail/jet_engine_fan
act "All subjects"
act Learn
act "Guided repair"
capture academy jet_engine
act "Leave mission"
act Tools
act "Create model"
act "Example stack"
act Separate
act "Next part"
capture studio local_
act "Exit studio"
act Explore
capture restored jet_engine
