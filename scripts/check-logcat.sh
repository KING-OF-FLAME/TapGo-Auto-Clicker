#!/usr/bin/env bash
# Fails if the emulator's logcat shows a crash or ANR in TapGo during the test run.
set -u
pkg_re='io\.github\.kingofflame\.tapgo'
log=$(adb logcat -d -b crash -b main -b system 2>/dev/null)
crashes=$(echo "$log" | grep -nE "FATAL EXCEPTION|ANR in $pkg_re" || true)
if echo "$log" | grep -qE "Process: $pkg_re|ANR in $pkg_re"; then
  echo "TapGo crashed or stopped responding during the tests:"
  echo "$log" | grep -A25 -E "FATAL EXCEPTION|ANR in $pkg_re" | head -120
  exit 1
fi
echo "Logcat check: no TapGo crashes or ANRs."
[ -n "$crashes" ] && echo "(Other processes logged crashes; not TapGo.)"
exit 0
