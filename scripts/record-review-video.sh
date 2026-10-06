#!/usr/bin/env bash
# Records the Accessibility-declaration review video on a running emulator: real app, real taps.
# Pass 1 (rehearsal) finds every button on screen; pass 2 replays the same flow quickly while recording,
# so the video has no long pauses.
# Usage: scripts/record-review-video.sh <debug-apk> <output.mp4> [debug-androidTest-apk]
set -u
APK="$1"; OUT="$2"; TEST_APK="${3:-}"
PKG="io.github.kingofflame.tapgo.debug"
SVC="$PKG/io.github.kingofflame.tapgo.automation.TapGoAccessibilityService"
WORK="$(mktemp -d)"; CACHE="$WORK/coords"; : > "$CACHE"
MODE=learn

dump() {
  adb shell uiautomator dump --windows /sdcard/ui.xml >/dev/null 2>&1 || adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$WORK/ui.xml" >/dev/null 2>&1
}

find_xy() { # $1 text or content-desc; prints "x y"
  python3 - "$1" "$WORK/ui.xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
want = sys.argv[1].lower()
try:
    root = ET.parse(sys.argv[2]).getroot()
except Exception:
    sys.exit(0)
exact, loose = None, None
for n in root.iter("node"):
    t = (n.get("text") or "").lower(); d = (n.get("content-desc") or "").lower()
    m = re.findall(r"\d+", n.get("bounds") or "")
    if len(m) != 4:
        continue
    x1, y1, x2, y2 = map(int, m)
    if x2 <= x1 or y2 <= y1:
        continue
    c = ((x1 + x2) // 2, (y1 + y2) // 2)
    if want in (t, d) and exact is None:
        exact = c
    elif loose is None and ((want in t and len(t) < len(want) + 25) or want in d):
        loose = c
best = exact or loose
if best:
    print(best[0], best[1])
PY
}

visible() {
  python3 - "$WORK/ui.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception as e:
    print("   (no ui dump)"); sys.exit(0)
seen = []
for n in root.iter("node"):
    for v in (n.get("text"), n.get("content-desc")):
        if v and v not in seen:
            seen.append(v)
print("   on screen:", " | ".join(seen)[:2500])
PY
  echo "   focus: $(adb shell dumpsys window | grep -m1 mCurrentFocus)"
  echo "   resumed: $(adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity')"
  echo "   logcat:"
  adb logcat -d -t 400 2>/dev/null | grep -i -E 'tapgo|AndroidRuntime|FATAL|ActivityTaskManager: START|Background activity|BAL|InputDispatcher|Navigation' | tail -25 | sed 's/^/     /'
  adb logcat -c 2>/dev/null || true
}

press() { # $1 method, $2 x, $3 y
  case "$1" in
    tap) adb shell input tap "$2" "$3" ;;
    hold) adb shell input swipe "$2" "$3" "$2" "$3" 180 ;;
    motion) adb shell input motionevent DOWN "$2" "$3"; sleep 0.15; adb shell input motionevent UP "$2" "$3" ;;
  esac
}

# tapv <step-id> <label> <expect>: presses <label> until <expect> is on screen ("settings" = Android
# Settings is in front). Each attempt re-reads the screen and cycles input methods; this also runs
# during the recording, because a busy emulator can drop a touch.
tapv() {
  local id="$1" label="$2" expect="$3" xy m i
  local methods=(tap tap hold motion tap)
  for i in 0 1 2 3 4; do
    dump; xy="$(find_xy "$label")"
    if [ -z "$xy" ]; then
      # The press may already have worked and the screen moved on.
      if on_screen "$expect"; then echo "ok $id (already moved on)"; return 0; fi
      sleep 1; continue
    fi
    m="${methods[$i]}"; press "$m" $xy
    sleep 3; dump
    if on_screen "$expect"; then echo "ok $id: $label via $m @ $xy"; return 0; fi
    echo "retry $id ($m had no effect)"
  done
  echo "FAILED $id: $label"; visible; return 1
}

on_screen() {
  if [ "$1" = settings ]; then grep -q 'package="com.android.settings"' "$WORK/ui.xml"; else [ -n "$(find_xy "$1")" ]; fi
}

# tap <step-id> <label> [attempts]: learn finds and caches the position; play reuses it instantly.
tap() {
  local id="$1" label="$2" tries="${3:-8}" xy
  if [ "$MODE" = play ]; then
    xy="$(grep -P "^$id\t" "$CACHE" | cut -f2)"
    [ -z "$xy" ] && return 1
    adb shell input tap $xy; return 0
  fi
  for _ in $(seq "$tries"); do
    dump; xy="$(find_xy "$label")"
    if [ -n "$xy" ]; then printf '%s\t%s\n' "$id" "$xy" >> "$CACHE"; adb shell input tap $xy; echo "found $id: $label @ $xy"; return 0; fi
    sleep 1
  done
  echo "not found $id: $label"; visible; return 1
}

pause() { # $1 seconds in the recording; rehearsal waits longer so screens can settle before dumping
  if [ "$MODE" = play ]; then sleep "$1"; else sleep 2; fi
}

reset_app() {
  adb shell am force-stop "$PKG" || true
  adb shell am force-stop com.android.settings || true
  adb shell settings delete secure enabled_accessibility_services >/dev/null 2>&1 || true
  adb shell pm clear "$PKG" >/dev/null
  adb shell input keyevent KEYCODE_HOME
  sleep 3
}

flow() {
  adb shell am start -n "$PKG/io.github.kingofflame.tapgo.MainActivity" >/dev/null 2>&1
  pause 4
  tapv welcome "Get started" "Continue"; pause 2
  tapv how "Continue" "I agree, continue"; pause 2
  # Prominent disclosure: scroll slowly so every section is readable.
  for _ in 1 2 3 4; do
    adb shell input swipe $((W/2)) $((H*70/100)) $((W/2)) $((H*40/100)) 900
    pause 2.5
  done
  tapv agree "I agree, continue" "Open Accessibility settings"; pause 2
  tapv opensettings "Open Accessibility settings" settings || adb shell am start -a android.settings.ACCESSIBILITY_SETTINGS >/dev/null 2>&1
  pause 2.5
  tapv service "TapGo gestures" "Use TapGo gestures" || {
    adb shell input swipe $((W/2)) $((H*75/100)) $((W/2)) $((H*30/100)) 600; sleep 2
    tapv service2 "TapGo gestures" "Use TapGo gestures"
  }
  pause 2
  tapv toggle "Use TapGo gestures" "Allow"; pause 2
  tap allow "Allow" 3 || true
  pause 2.5
  # Make sure the service is on even if Settings' layout differs on this emulator image.
  adb shell settings put secure enabled_accessibility_services "$SVC"
  adb shell settings put secure accessibility_enabled 1
  adb shell am start -n "$PKG/io.github.kingofflame.tapgo.MainActivity" >/dev/null 2>&1
  pause 3
  tapv finish "Finish" "Quick Auto Click" || true
  pause 2.5
  pause 3
  pause 3
}

W=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f1)
H=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f2)
echo "screen ${W}x${H}"

adb install -r -g "$APK" >/dev/null
[ -n "$TEST_APK" ] && adb install -r -g "$TEST_APK" >/dev/null
adb shell settings put system show_touches 1
adb shell settings put global hide_error_dialogs 1 || true
# No network: ads don't load, so the slow software-rendered emulator stays responsive.
adb shell svc wifi disable || true
adb shell svc data disable || true

# TapGo in use, recorded first on the clean emulator: the app's end-to-end test opens TapGo's
# floating controls over a demo screen, presses Play so the accessibility service performs real
# taps, then stops a run with Stop. This must run before any `uiautomator dump`, which suspends
# other accessibility services for the rest of the session. The segment goes at the end of the video.
if [ -n "$TEST_APK" ]; then
  echo "== in-use segment =="
  adb shell rm -f /sdcard/review2.mp4
  adb shell "screenrecord --size 720x1520 --bit-rate 6000000 --time-limit 175 /sdcard/review2.mp4" &
  REC2=$!
  sleep 2
  adb shell am instrument -w -r \
    -e class io.github.kingofflame.tapgo.e2e.GestureEndToEndTest#tapsLandOnTheTarget,io.github.kingofflame.tapgo.e2e.GestureEndToEndTest#stopHaltsAnEndlessRun \
    "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | grep -E 'INSTRUMENTATION_STATUS: stack=|OK \(|FAILURES|Tests run|Error|Exception' | head -20
  sleep 2
  adb shell pkill -SIGINT screenrecord || true
  wait "$REC2" 2>/dev/null || true
  sleep 2
fi

echo "== rehearsal =="
reset_app
flow
echo "cached steps:"; cat "$CACHE"

echo "== recording =="
MODE=play
reset_app
adb shell rm -f /sdcard/review.mp4
adb shell "screenrecord --size 720x1520 --bit-rate 6000000 --time-limit 175 /sdcard/review.mp4" &
REC=$!
sleep 2
flow
adb shell am force-stop "$PKG" || true
sleep 1
adb shell pkill -SIGINT screenrecord || true
wait "$REC" 2>/dev/null || true
sleep 3
adb pull /sdcard/review.mp4 "$OUT"
adb pull /sdcard/review2.mp4 "${OUT%.mp4}-2.mp4" 2>/dev/null || true
ls -l "${OUT%.mp4}"*
