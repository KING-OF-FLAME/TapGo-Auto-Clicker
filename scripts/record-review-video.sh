#!/usr/bin/env bash
# Records the Accessibility-declaration review video on a running emulator: real app, real taps.
# Usage: scripts/record-review-video.sh <debug-apk> <output.mp4>
set -u
APK="$1"; OUT="$2"
PKG="io.github.kingofflame.tapgo.debug"
SVC="$PKG/io.github.kingofflame.tapgo.automation.TapGoAccessibilityService"
WORK="$(mktemp -d)"

ui_center() { # $1 = text or content-desc substring; prints "x y" or nothing
  adb shell uiautomator dump --windows /sdcard/ui.xml >/dev/null 2>&1 || adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$WORK/ui.xml" >/dev/null 2>&1 || return 0
  python3 - "$1" "$WORK/ui.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
want = sys.argv[1].lower()
try:
    root = ET.parse(sys.argv[2]).getroot()
except Exception:
    sys.exit(0)
best = None
for n in root.iter("node"):
    t = (n.get("text") or "").lower(); d = (n.get("content-desc") or "").lower()
    if want == t or want == d or (want in t and len(t) < len(want) + 25) or want in d:
        m = re.findall(r"\d+", n.get("bounds") or "")
        if len(m) == 4:
            x1, y1, x2, y2 = map(int, m)
            if x2 > x1 and y2 > y1:
                best = ((x1 + x2) // 2, (y1 + y2) // 2); break
if best:
    print(best[0], best[1])
PY
}

visible() { # prints the texts on screen (debug when a step is not found)
  python3 - "$WORK/ui.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception as e:
    print("   (no ui dump:", e, ")"); sys.exit(0)
seen = []
for n in root.iter("node"):
    for v in (n.get("text"), n.get("content-desc")):
        if v and v not in seen:
            seen.append(v)
print("   on screen:", " | ".join(seen)[:600])
PY
}

tap_text() { # $1 text, $2 attempts (default 8)
  local tries="${2:-8}" xy
  for _ in $(seq "$tries"); do
    xy="$(ui_center "$1")"
    if [ -n "$xy" ]; then adb shell input tap $xy; echo "tapped: $1"; sleep 1.5; return 0; fi
    sleep 1
  done
  echo "not found: $1"; visible; return 1
}

W=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f1)
H=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f2)

adb install -r -g "$APK" >/dev/null
adb shell settings put system show_touches 1
adb shell settings delete secure enabled_accessibility_services || true
adb shell pm clear "$PKG" >/dev/null
adb shell input keyevent KEYCODE_HOME; sleep 1

adb shell rm -f /sdcard/review.mp4
adb shell "screenrecord --bit-rate 4000000 --time-limit 170 /sdcard/review.mp4" &
REC=$!
sleep 2

adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 4
tap_text "Get started"
sleep 1.5
tap_text "Continue"
sleep 2
# Prominent disclosure: scroll slowly through the whole notice.
for _ in 1 2 3 4 5; do
  adb shell input swipe $((W/2)) $((H*65/100)) $((W/2)) $((H*35/100)) 700
  sleep 2
done
sleep 1
tap_text "I agree, continue"
sleep 2
tap_text "Open Accessibility settings"
sleep 3
# Android settings: try the real path, fall back to enabling the same service from the shell.
tap_text "Downloaded apps" 4 || tap_text "Installed apps" 2 || true
tap_text "TapGo gestures" 4 || true
tap_text "Use TapGo gestures" 3 || tap_text "TapGo gestures" 2 || true
tap_text "Allow" 3 || tap_text "OK" 2 || true
sleep 2
adb shell settings put secure enabled_accessibility_services "$SVC"
adb shell settings put secure accessibility_enabled 1
sleep 3
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -n "$PKG/io.github.kingofflame.tapgo.MainActivity" >/dev/null 2>&1
sleep 4
tap_text "Finish" 3 || true
sleep 2
tap_text "Quick Auto Click" 6
sleep 2
tap_text "Show floating controls" 6
sleep 3
# Show the target app the taps land on, then press Play on the floating controls.
adb shell am start -a android.settings.SETTINGS >/dev/null 2>&1
sleep 3
tap_text "Start automation" 6
sleep 8
tap_text "Stop automation" 4 || true
sleep 3

adb shell am force-stop "$PKG" || true
sleep 2
adb shell pkill -SIGINT screenrecord || true
wait "$REC" 2>/dev/null || true
sleep 3
adb pull /sdcard/review.mp4 "$OUT"
ls -l "$OUT"
