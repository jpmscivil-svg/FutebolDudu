#!/usr/bin/env bash
set -euo pipefail
mkdir -p smoke-results
adb install -r smoke-apks/app-debug.apk
adb install -r smoke-apks/app-debug-androidTest.apk
adb logcat -c || echo "Warning: legacy emulator refused to clear logs; checking only app crashes."
adb shell am instrument -w -r pt.dudu.futebol.test/pt.dudu.futebol.SmokeRunner | tee smoke-results/instrumentation.txt
grep -q 'DUDU_SMOKE_PASS' smoke-results/instrumentation.txt
adb shell am force-stop pt.dudu.futebol
adb shell am start -W -n pt.dudu.futebol/.MainActivity | tee smoke-results/cold-start.txt
adb shell input keyevent KEYCODE_HOME
adb shell am start -W -n pt.dudu.futebol/.MainActivity | tee smoke-results/warm-start.txt
adb shell dumpsys gfxinfo pt.dudu.futebol reset
# Record actual scrolling, with fixture photos. Emulator timings are diagnostic only.
read W H < <(adb shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+' | tr 'x' ' ' | tr -d '\r')
for i in $(seq 1 12); do adb shell input swipe "$((W/2))" "$((H*3/4))" "$((W/2))" "$((H/3))" 300; done
sleep 2
adb shell dumpsys meminfo pt.dudu.futebol > smoke-results/memory.txt
adb shell dumpsys gfxinfo pt.dudu.futebol > smoke-results/frames.txt
adb shell dumpsys jobscheduler > smoke-results/jobs.txt
adb exec-out screencap -p > smoke-results/screenshot.png
adb logcat -d -s AndroidRuntime:E > smoke-results/runtime-errors.txt
if grep -Eq 'Process: pt\.dudu\.futebol([,: ]|$)' smoke-results/runtime-errors.txt; then exit 1; fi
