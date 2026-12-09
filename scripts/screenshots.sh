#!/usr/bin/env bash
# Captures real screenshots of the debug APK on the CI emulator.
set -u
PKG=com.sheshield.sos
OUT=docs/screenshots
mkdir -p "$OUT"
ui() { python3 scripts/ui.py "$@" || true; }
shot() { sleep "${2:-2}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "saved $1"; }
type_text() { adb shell input text "$(echo "$1" | sed 's/ /%s/g')"; sleep 0.5; }

adb install -r -g app/build/outputs/apk/debug/app-debug.apk
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION SEND_SMS CALL_PHONE READ_PHONE_STATE RECORD_AUDIO CAMERA POST_NOTIFICATIONS READ_CONTACTS; do
  adb shell pm grant $PKG android.permission.$p 2>/dev/null || true
done
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb emu geo fix 77.5946 12.9716 2>/dev/null || true
adb shell cmd uimode night no 2>/dev/null || true
# Silence the emulator so the siren test doesn't matter, and keep the status bar clean.
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930 >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 82 -e plugged false >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile show -e level 4 -e datatype 4g >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null

adb shell am start -W -n $PKG/.ui.MainActivity
sleep 6
shot 01_welcome 1

# Fill the welcome dialog.
ui tap "Your name";            type_text "Priya"
ui tap "Contact name";         type_text "Mom"
ui tap "Mobile number";        type_text "9876543210"
adb shell input keyevent 111   # hide keyboard
shot 02_welcome_filled 1
ui tap "Save & continue setup"
shot 03_safety_setup 3

adb shell input keyevent 4     # back to Home
adb emu geo fix 77.5946 12.9716 2>/dev/null || true
shot 04_home 5

ui tap "Contacts";  shot 05_contacts 2
ui tap "Helplines"; shot 06_helplines 2
ui tap "Settings";  shot 07_settings 2
ui tap "Alarm";     shot 08_settings_alarm 2
ui tap "Home";      sleep 2

# Trigger an SOS on the emulator (fake SIM, nothing real is sent).
ui tapdesc "Emergency SOS button"
shot 09_sos_countdown 1
sleep 6
shot 10_sos_active 4
ui tap "I'm safe"
sleep 3
ui tap "History";   shot 11_history 3

ls -la "$OUT"
