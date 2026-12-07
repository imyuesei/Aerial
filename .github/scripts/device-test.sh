#!/usr/bin/env bash
# Runs the built APK on an Android emulator: launches it, plays by tapping, and collects
# the game's console diagnostics, a screen recording and screenshots into ./diag
set -x
mkdir -p diag
adb wait-for-device
adb shell wm size | tee diag/screen.txt
SIZE=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
X=$((W / 2)); Y=$((H * 3 / 5))
adb shell dumpsys package com.google.android.webview | grep -m2 versionName | tee diag/webview.txt
adb install -r Aerial.apk
adb logcat -c
adb shell am start -W -n com.aerial.game/.MainActivity
sleep 6
adb exec-out screencap -p > diag/1_title.png
adb shell screenrecord --time-limit 25 /sdcard/play.mp4 &
REC=$!
sleep 1
# play: tap rhythmically for ~22 s (restarting after crashes)
END=$((SECONDS + 22))
while [ $SECONDS -lt $END ]; do adb shell input tap $X $Y; sleep 0.28; done
wait $REC
adb exec-out screencap -p > diag/2_play.png
adb pull /sdcard/play.mp4 diag/play.mp4
sleep 4
adb logcat -d -s AerialJS:I chromium:I > diag/logcat.txt
grep -c "\[diag\]" diag/logcat.txt || true
tail -n 30 diag/logcat.txt
true
