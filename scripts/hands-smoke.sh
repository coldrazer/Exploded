#!/usr/bin/env bash
# Fresh 2.4 debug launch, Jet engine, unmodified PICO 6.3 emulator window.
# Points are projections of the model entities at the default camera pose.
set -euo pipefail
export ANDROID_SERIAL=${ANDROID_SERIAL:-$(adb get-serialno)}
# PICO's input commands select their AVD separately from Android platform-tools.
export ADB_SERIAL="$ANDROID_SERIAL" PICO_CLI_DEVICE="$ANDROID_SERIAL"
[[ $ANDROID_SERIAL == emulator-* ]] || { echo "Choose an emulator with ANDROID_SERIAL" >&2; exit 1; }
package=com.lennie.exploded
pid=$(adb shell pidof -s "$package")
original=$(pico-cli emulator input status --format json | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["mode"])')
scratch=$(mktemp -d)
cleanup() {
    rm -rf "$scratch"
    pico-cli emulator input mode "$original" >/dev/null
}
trap cleanup EXIT
pico-cli camera reset -d "$ANDROID_SERIAL" >/dev/null
pico-cli emulator input mode controller_right >/dev/null
sleep 1
actions() {
    adb logcat -d --pid="$pid" -s EXPLODED/hands:I -v raw | sed '/^------/d;/^$/d'
}
last=$(actions | wc -l)
expect() {
    local current
    for _ in {1..16}; do
        sleep .15
        actions >"$scratch/actions"
        current=$(wc -l <"$scratch/actions")
        if (( current > last )); then
            [[ $(tail -1 "$scratch/actions") == "$1" ]] || break
            echo "Verified $1"
            last=$current
            sleep .75
            return 0
        fi
    done
    echo "Expected $1, observed the following actions" >&2
    tail -6 "$scratch/actions" >&2
    return 1
}
tap() {
    pico-cli emulator input tap --source controller --x "$1" --y "$2" --hold-ms "$3" >/dev/null
}
drag() {
    python3 - "$1" "$2" "$3" "$4" >"$scratch/path" <<'PY'
import json, sys
x,y,u,v=map(float,sys.argv[1:])
print(json.dumps([dict(x=x+(u-x)*i/30,y=y+(v-y)*i/30,atMs=i*19) for i in range(31)]))
PY
    pico-cli emulator input drag "$scratch/path" --source controller --hold-before-ms "$5" --hold-after-ms 150 >/dev/null
}
tap .511 .499 150
expect "jet_engine fan OPEN"
tap .533 .504 150
expect "detail/jet_engine_fan p0_foil OPEN"
tap .572 .500 930
expect "detail/jet_engine_fan_0 p1_camber UP"
drag .533 .504 .536 .451 95
expect "detail/jet_engine_fan p0_foil PARK"
drag .536 .451 .570 .455 510
expect "detail/jet_engine_fan p0_foil TURN"
tap .536 .451 920
expect "detail/jet_engine_fan p0_foil SNAP"
test "$pid" = "$(adb shell pidof -s "$package")"
