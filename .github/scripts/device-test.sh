#!/usr/bin/env bash
# Smoke test on an Android emulator: install, launch, play by tapping, then collect screenshots,
# a screen recording, frame statistics and the app's log into ./diag. Fails if the app crashed.
set -x
mkdir -p diag
adb wait-for-device
SIZE=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
X=$((W / 2)); Y=$((H * 3 / 5))
adb install -r Aerial.apk
adb logcat -c
adb shell am start -W -n com.aerial.game/.MainActivity
sleep 6
adb exec-out screencap -p > diag/1_title.png
adb shell screenrecord --time-limit 25 /sdcard/play.mp4 &
REC=$!
sleep 1
# play: tap rhythmically for ~22 s (restarting after each fall)
END=$((SECONDS + 22))
while [ $SECONDS -lt $END ]; do adb shell input tap $X $Y; sleep 0.28; done
wait $REC
adb exec-out screencap -p > diag/2_play.png
adb pull /sdcard/play.mp4 diag/play.mp4
# background + foreground once (pause / resume path)
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -n com.aerial.game/.MainActivity; sleep 3
adb exec-out screencap -p > diag/3_resumed.png
adb shell dumpsys gfxinfo com.aerial.game > diag/gfxinfo.txt
adb logcat -d > diag/logcat.txt
PID=$(adb shell pidof com.aerial.game)
echo "pid after test: $PID"
if grep -q "FATAL EXCEPTION" diag/logcat.txt || [ -z "$PID" ]; then
  echo "APP CRASHED"; grep -A 30 "FATAL EXCEPTION" diag/logcat.txt; exit 1
fi
echo "no crash"
