#!/usr/bin/env bash
set -euo pipefail
mkdir -p smoke-results
adb install -r smoke-apks/app-debug.apk
adb install -r smoke-apks/app-debug-androidTest.apk
adb logcat -c
adb shell am instrument -w -r pt.dudu.futebol.test/pt.dudu.futebol.SmokeRunner | tee smoke-results/instrumentation.txt
grep -q 'DUDU_SMOKE_PASS' smoke-results/instrumentation.txt
adb shell am force-stop pt.dudu.futebol
adb shell am start -W -n pt.dudu.futebol/.MainActivity | tee smoke-results/cold-start.txt
adb shell input keyevent KEYCODE_HOME
adb shell am start -W -n pt.dudu.futebol/.MainActivity | tee smoke-results/warm-start.txt
adb shell dumpsys meminfo pt.dudu.futebol > smoke-results/memory.txt
adb shell dumpsys gfxinfo pt.dudu.futebol > smoke-results/frames.txt
adb shell dumpsys jobscheduler > smoke-results/jobs.txt
adb exec-out screencap -p > smoke-results/screenshot.png
adb logcat -d -s AndroidRuntime:E > smoke-results/runtime-errors.txt
if grep -q 'FATAL EXCEPTION' smoke-results/runtime-errors.txt; then exit 1; fi
