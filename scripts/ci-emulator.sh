#!/bin/bash
# The emulator CI runs the instrumented tests on. Booting it and waiting until it is calm takes
# minutes, so CI does that once, keeps the result in its cache, and resumes from there.
#
# Usage: scripts/ci-emulator.sh prepare   install and boot it, take a snapshot, stop it
#        scripts/ci-emulator.sh start     resume from the snapshot, ready for tests
# Needs ANDROID_HOME and adb on the PATH. The virtual device is kept in $ANDROID_AVD_HOME.
# What CI caches is chosen by this file's contents: any change here makes it prepare a new one.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build

image='system-images;android-34;default;x86_64'
snapshot=ready
export ANDROID_SERIAL=emulator-5554
# Said explicitly, so that avdmanager and the emulator agree on it whatever else is set.
export ANDROID_AVD_HOME=${ANDROID_AVD_HOME:?}

# Starts the emulator with the given options and waits until it is ready.
boot() {
    nohup "$ANDROID_HOME/emulator/emulator" -avd ci -port 5554 -no-window -no-audio -no-boot-anim \
        -gpu swiftshader_indirect -memory 4096 -no-snapshot-save "$@" > build/emulator.log 2>&1 &
    emulator=$!
    trap 'status=$?; [ $status = 0 ] || tail -n 100 build/emulator.log; exit $status' EXIT
    # "System UI isn't responding" and the like, common on slow machines, would cover the app.
    local deadline=$((SECONDS + 300))
    until timeout 20 adb shell settings put global hide_error_dialogs 1 2> /dev/null; do
        kill -0 $emulator 2> /dev/null || { echo "::error::The emulator has stopped"; exit 1; }
        [ $SECONDS -lt $deadline ] || { echo "::error::The emulator did not start in 5 minutes"; exit 1; }
        sleep 2
    done
    scripts/wait-for-device.sh -t 600
}

case ${1:-} in
    prepare)
        sdk=$ANDROID_HOME/cmdline-tools/latest/bin
        (yes 2> /dev/null || true) | "$sdk/sdkmanager" --install emulator platform-tools "$image" > /dev/null
        mkdir -p "$ANDROID_AVD_HOME"
        echo no | "$sdk/avdmanager" create avd --force --name ci --package "$image" --device pixel_6
        boot -no-snapshot-load
        for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
            adb shell settings put global $scale 0
        done
        adb emu avd snapshot save $snapshot | tee /dev/stderr | grep -q OK
        adb emu kill
        # Its files are complete only once it has exited.
        timeout 120 tail --pid=$emulator -f /dev/null
        ;;
    start)
        # Boots normally if the snapshot can't be used.
        boot -snapshot $snapshot
        ;;
    *)
        echo "usage: $0 prepare|start" >&2
        exit 2
        ;;
esac
