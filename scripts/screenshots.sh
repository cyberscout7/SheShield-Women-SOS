#!/usr/bin/env bash
# Captures real screenshots of the debug APK on the CI emulator.
# Navigation uses debug-only intent extras (see MainActivity.handleIntent), because the
# pulsing SOS animation never lets uiautomator see an "idle" screen.
set -u
PKG=com.sheshield.sos
ACT=$PKG/.ui.MainActivity
OUT=docs/screenshots
mkdir -p "$OUT"
shot() { sleep "${2:-3}"; timeout 20 adb exec-out screencap -p > "$OUT/$1.png" && echo "saved $1"; }
open_app() { timeout 30 adb shell am start -f 0x20000000 -n $ACT "$@" >/dev/null; }
route() { open_app --es demo_route "$1"; }

adb install -r -g app/build/outputs/apk/debug/app-debug.apk
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION ACCESS_BACKGROUND_LOCATION SEND_SMS CALL_PHONE READ_PHONE_STATE RECORD_AUDIO CAMERA POST_NOTIFICATIONS READ_CONTACTS; do
  adb shell pm grant $PKG android.permission.$p 2>/dev/null || true
done
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
timeout 10 adb emu geo fix 77.5946 12.9716 || true
# Clean demo status bar.
adb shell settings put global sysui_demo_allowed 1
for args in "enter" "clock -e hhmm 0930" "battery -e level 82 -e plugged false" "network -e mobile show -e level 4 -e datatype 4g" "notifications -e visible false"; do
  adb shell am broadcast -a com.android.systemui.demo -e command $args >/dev/null
done

timeout 30 adb shell am start -W -n $ACT >/dev/null
shot 01_welcome 8

open_app --ez demo_seed true --es demo_route setup
shot 02_safety_setup 5
adb shell input swipe 540 1800 540 700 300
shot 03_safety_setup_more 2

timeout 10 adb emu geo fix 77.5946 12.9716 || true
route home;      shot 04_home 6
route contacts;  shot 05_contacts
route helplines; shot 06_helplines
route settings;  shot 07_settings

# SOS on the emulator (fake SIM and fake numbers, nothing real is sent).
route home; sleep 2
open_app -a com.sheshield.sos.action.TRIGGER_SOS
shot 08_sos_countdown 1
sleep 6
adb shell input keyevent KEYCODE_ENDCALL || true
route home
shot 09_sos_active 3

open_app --ez demo_safe true --es demo_route history
shot 10_history 5

ls -la "$OUT"
