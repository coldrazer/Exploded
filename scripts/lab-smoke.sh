#!/usr/bin/env bash
# Run with the app open on Explore > Jet engine in the official PICO emulator.
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_SERIAL=${ANDROID_SERIAL:-$(adb get-serialno)}
target=com.lennie.exploded
output=${1:-recordings/labs}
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
    pico-cli capture screenshot -d "$ANDROID_SERIAL" --spatial --size 1600x1000 --replace --out "$output/lab_$3.png"
}
act Lab
act Max
act "Increase Bypass +"
act "Next station"
act Isolate
act "Next station"
act "Zoom in"
capture jet_engine 28 rotor
act "Show all"
capture jet_engine 28 engine
act Explore
act "02 Golden Gate Bridge Follow the load path ›"
act Lab
act Assemble
act Right
act "Increase Load +"
act "Next station"
capture golden_gate 9 bridge
act Explore
act "03 Computer Inside a desktop PC ›"
act Lab
act "4K"
act "Single channel"
act "Find bottleneck"
capture computer 9 computer
act Isolate
act "Previous"
act "Zoom in"
capture computer 9 board
act "Show all"
act Explore
act "04 Song Hear four separate tracks ›"
act Lab
act Bass
act "Toggle hit"
act "Play song"
act "Decrease Level −"
act "Increase Pan L / R +"
capture song 20 song
act Solo
act "Full mix"
act Stop
act Explore
act "05 Research paper Trace a claim to its data ›"
act Lab
act "Null distribution"
capture paper 24 study
act Hat
act "Increase Bass shift +"
act "Reset analysis"
act "Exit lab"
act "01 Jet engine From intake to thrust ›"
test "$pid" = "$(adb shell pidof -s "$target")"
