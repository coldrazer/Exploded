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
capture jet_engine jet_engine
act Parts
act "Explore Fan Inside"
capture detail/jet_engine_fan fan_open
act Assemble
capture detail/jet_engine_fan fan_closed
act Pause
act "1×"
act Run
act "Go deeper"
capture detail/jet_engine_fan_0 depth_blade
act Isolate
act "Zoom in"
act "Show all"
act "Whole model"
act "Explore Low-pressure shaft Inside"
act Next
act "Go deeper"
capture detail/jet_engine_shaft_1 bearing
act Assemble
capture detail/jet_engine_shaft_1 bearing_closed
act "All subjects"
act "02 Golden Gate Bridge Follow the load path ›"
act Assemble
capture golden_gate golden_gate
act "Load path"
act Next
act Next
act Next
capture golden_gate path
act Next
act "Explode inside"
capture detail/golden_gate_cables depth_cable
act Assemble
capture detail/golden_gate_cables clamp
act "Go deeper"
act "Go deeper"
act Next
act "Go deeper"
capture detail/golden_gate_cables_0_0_1 depth_zinc
act "Up one level"
act "All subjects"
act "03 Computer Inside a desktop PC ›"
capture computer computer
act Parts
act "Explore Processor Inside"
capture detail/computer_cpu processor
act Assemble
capture detail/computer_cpu package
act "Go deeper"
act Next
act "Go deeper"
act "Go deeper"
capture detail/computer_cpu_0_1_0 gate
act "Go deeper"
capture detail/computer_cpu_0_1_0_0 depth_transistor
act "All subjects"
act "04 Song Hear four separate tracks ›"
capture song song
act Parts
act "Explore Bass line Inside"
act Run
act Next
act "Go deeper"
capture detail/song_bass_1 depth_bass
act Pause
act "All subjects"
act "05 Research paper Trace a claim to its data ›"
capture paper paper
act Parts
act "Explore Results Inside"
act Next
act "Go deeper"
capture detail/paper_results_1 depth_counts
act "All subjects"
act "01 Jet engine From intake to thrust ›"
