#!/usr/bin/env bash
set -eu
cd birds-meteo
mkdir -p app/build/reports/device
adb shell getprop sys.boot_completed
if timeout --kill-after=20s 360s gradle --no-daemon :app:connectedDebugAndroidTest; then
    exit 0
else
    status=$?
    timeout 10s adb logcat -b crash -d -t 200 > app/build/reports/device/crashes.txt || true
    timeout 10s adb exec-out screencap -p > app/build/reports/device/last-frame.png || true
    exit "$status"
fi
