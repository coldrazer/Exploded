#!/usr/bin/env bash
# Run with the app open on Explore > Jet engine in the official PICO emulator.
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_SERIAL=${ANDROID_SERIAL:-$(adb get-serialno)}
target=com.lennie.exploded
output=${1:-recordings/depth}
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
    adb logcat --pid="$pid" -d -s EXPLODED/render | grep -F "model $1 loaded:" | grep -F ', 0 failed'
    pico-cli capture screenshot -d "$ANDROID_SERIAL" --spatial --size 1600x1000 --replace --out "$output/$2.png"
}
act Parts
act "2    Fan"
act "Explode inside"
act Assemble
act Explode
act "Go deeper"
capture detail/jet_engine_fan_0 depth_blade
act Isolate
act "Zoom in"
act "Show all"
act "Up one level"
act "Whole model"
act Explore
act "02 Golden Gate Bridge Follow the load path ›"
act Assemble
capture golden_gate golden_gate
act Lab
act Right
act "Increase Load +"
capture golden_gate lab_bridge
act Parts
act "Explore Main cables Inside"
capture detail/golden_gate_cables depth_cable
act "Go deeper"
act "Go deeper"
act Next
act "Go deeper"
capture detail/golden_gate_cables_0_0_1 depth_zinc
act "All subjects"
act "03 Computer Inside a desktop PC ›"
act Parts
act "Explore Processor Inside"
act "Go deeper"
act Next
act "Go deeper"
act "Go deeper"
act "Go deeper"
capture detail/computer_cpu_0_1_0_0 depth_transistor
act "All subjects"
act "04 Song Hear four separate tracks ›"
act Parts
act "Explore Bass line Inside"
act Next
act "Go deeper"
capture detail/song_bass_1 depth_bass
act "All subjects"
act "05 Research paper Trace a claim to its data ›"
act Parts
act "Explore Results Inside"
act Next
act "Go deeper"
capture detail/paper_results_1 depth_counts
act "All subjects"
act "01 Jet engine From intake to thrust ›"
test "$pid" = "$(adb shell pidof -s "$target")"
