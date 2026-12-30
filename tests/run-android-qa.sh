#!/usr/bin/env bash
# GitHub-hosted CI only: fresh emulator, no personal device or signing credentials.
set -euo pipefail
: "${ANDROID_HOME:?ANDROID_HOME required}"
: "${RUNNER_TEMP:?Runner temp required}"
ADB="$ANDROID_HOME/platform-tools/adb"
EMULATOR="$ANDROID_HOME/emulator/emulator"
# 22.0 emits a devices.xml error for API 33 r17 and exits 0 without creating the AVD.
# Use the official side-by-side 12.0 AVD manager; retain current tools for every other step.
AVDMANAGER="$ANDROID_HOME/cmdline-tools/12.0/bin/avdmanager"
APK="app/build/outputs/apk/debug/app-debug.apk"
TEST_APK="app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
SERIAL=emulator-5554
PKG=io.github.batlh.gesundheitsbuch.qa
TEST=io.github.batlh.gesundheitsbuch.qa.test/io.github.batlh.gesundheitsbuch.JournalQaInstrumentation
test -s "$APK"; test -s "$TEST_APK"
test -c /dev/kvm
# Do not operate any pre-existing device.
"$ADB" start-server
if "$ADB" devices | tail -n +2 | grep -q '[^[:space:]]'; then
  echo "Unexpected existing ADB device; refusing test." >&2; exit 1
fi
test -x "$AVDMANAGER"
# Ensure both creator and emulator use the same fresh, private CI registry.
export ANDROID_AVD_HOME="$RUNNER_TEMP/gj-r01-avds"
mkdir -p "$ANDROID_AVD_HOME"
AVD_DIR="$ANDROID_AVD_HOME/gj_r01_ci.avd"
AVD_INI="$ANDROID_AVD_HOME/gj_r01_ci.ini"
IMAGE="$ANDROID_HOME/system-images/android-33/google_apis/x86_64"
for f in source.properties package.xml system.img; do test -s "$IMAGE/$f"; done
cat "$ANDROID_HOME/cmdline-tools/12.0/source.properties"
cat "$IMAGE/source.properties"
grep -Fxq 'AndroidVersion.ApiLevel=33' "$IMAGE/source.properties"
grep -Fxq 'SystemImage.Abi=x86_64' "$IMAGE/source.properties"
grep -Fxq 'SystemImage.TagId=google_apis' "$IMAGE/source.properties"
# Default hardware profile is documented/supported. No image metadata fabricated.
# avdmanager can return 0 after a logged error, so require actual files and registry.
test ! -e "$AVD_INI"; test ! -e "$AVD_DIR"
printf 'no\n' | "$AVDMANAGER" create avd -n gj_r01_ci -k 'system-images;android-33;google_apis;x86_64' -p "$AVD_DIR"
test -s "$AVD_INI"; test -s "$AVD_DIR/config.ini"
grep -Fxq "path=$AVD_DIR" "$AVD_INI"
"$AVDMANAGER" list avd
names=$("$EMULATOR" -list-avds)
printf '%s\n' "$names"
grep -Fxq 'gj_r01_ci' <<< "$names"
python3 - "$AVD_DIR/config.ini" "$IMAGE" <<'PY'
import os,sys,pathlib
cfg=dict(line.strip().split('=',1) for line in pathlib.Path(sys.argv[1]).read_text().splitlines() if '=' in line)
assert cfg.get('abi.type')=='x86_64',cfg.get('abi.type')
assert pathlib.Path(os.environ['ANDROID_HOME'],cfg['image.sysdir.1']).resolve()==pathlib.Path(sys.argv[2]).resolve(),cfg.get('image.sysdir.1')
print('AVD registry and API33 x86_64 system image binding verified')
PY
"$EMULATOR" -avd gj_r01_ci -port 5554 -accel on -gpu swiftshader_indirect -no-window -no-audio -no-snapshot -no-boot-anim -no-metrics -wipe-data > "$RUNNER_TEMP/gj-emulator.log" 2>&1 &
EMU_PID=$!
# Record the exact direct child identity so a reused PID is never signalled.
EMU_START=""
read_emulator_stat() {
  local raw
  local -a fields
  IFS= read -r raw < "/proc/$EMU_PID/stat" 2>/dev/null || return 1
  # After the final ') ', index 0 is state, 1 is PPID, 19 is starttime.
  read -r -a fields <<< "${raw##*) }"
  [[ ${#fields[@]} -ge 20 ]] || return 1
  EMU_STATE=${fields[0]}
  EMU_PARENT=${fields[1]}
  EMU_BIRTH=${fields[19]}
}
if read_emulator_stat && [[ "$EMU_PARENT" == "$$" ]]; then EMU_START=$EMU_BIRTH; fi
emulator_state() {
  if [[ ! -e "/proc/$EMU_PID/stat" ]]; then echo exited; return; fi
  if ! read_emulator_stat; then
    if [[ ! -e "/proc/$EMU_PID/stat" ]]; then echo exited; else echo unknown; fi
    return
  fi
  if [[ -z "$EMU_START" || "$EMU_PARENT" != "$$" || "$EMU_BIRTH" != "$EMU_START" ]]; then
    echo foreign; return
  fi
  if [[ "$EMU_STATE" == Z || "$EMU_STATE" == X ]]; then echo exited; else echo running; fi
}
poll_emulator_exit() {
  local attempts="$1" state i
  for ((i=0;i<attempts;i++)); do
    state=$(emulator_state)
    [[ "$state" == running ]] || { echo "$state"; return; }
    sleep 0.25
  done
  emulator_state
}
cleanup() {
  local prior=$? state cleanup_rc=0 adb_rc=0 i adb_pid
  trap - EXIT
  set +e
  state=$(emulator_state)
  if [[ "$state" == running ]]; then
    echo "Cleanup: requesting shutdown of owned emulator $EMU_PID"
    # Bound adb itself, and do not wait indefinitely even if timeout cannot reap it.
    timeout --signal=TERM --kill-after=3s 10s "$ADB" -s "$SERIAL" emu kill >/dev/null 2>&1 &
    adb_pid=$!
    for ((i=0;i<60;i++)); do
      kill -0 "$adb_pid" 2>/dev/null || break
      sleep 0.25
    done
    if kill -0 "$adb_pid" 2>/dev/null; then
      echo "Cleanup: adb timeout supervisor did not exit within 15s" >&2
      cleanup_rc=1
      # Do not signal a potentially reused PID; timeout already delivered TERM/KILL.
    else
      wait "$adb_pid"; adb_rc=$?
      if ((adb_rc != 0)); then echo "Cleanup: adb shutdown returned $adb_rc; using owned-process fallback"; fi
    fi
    state=$(poll_emulator_exit 8)
    if [[ "$state" == running && "$(emulator_state)" == running ]]; then
      echo "Cleanup: sending TERM to owned emulator $EMU_PID"
      kill -TERM "$EMU_PID" 2>/dev/null
      state=$(poll_emulator_exit 20)
    fi
    if [[ "$state" == running && "$(emulator_state)" == running ]]; then
      echo "Cleanup: sending KILL to owned emulator $EMU_PID"
      kill -KILL "$EMU_PID" 2>/dev/null
      state=$(poll_emulator_exit 20)
    fi
  fi
  state=$(emulator_state)
  if [[ "$state" == exited ]]; then
    # Only reap a terminal child. Its signal exit is expected during fallback.
    wait "$EMU_PID" >/dev/null 2>&1
    echo "Cleanup: owned emulator exited and was reaped"
  else
    echo "Cleanup: emulator state=$state; refusing further signals or unbounded wait" >&2
    cleanup_rc=1
  fi
  # A failed test always wins; otherwise a cleanup failure must fail the job.
  if ((prior != 0)); then exit "$prior"; fi
  exit "$cleanup_rc"
}
trap cleanup EXIT
boot=0
for i in $(seq 1 60); do
  kill -0 "$EMU_PID" 2>/dev/null || { tail -100 "$RUNNER_TEMP/gj-emulator.log"; exit 1; }
  state=$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
  if [[ "$state" == 1 ]]; then boot=1; break; fi
  sleep 5
done
if [[ "$boot" != 1 ]]; then tail -100 "$RUNNER_TEMP/gj-emulator.log"; echo "Android 13 boot timed out"; exit 1; fi
[[ "$("$ADB" -s "$SERIAL" shell getprop ro.build.version.sdk | tr -d '\r')" == 33 ]]
"$ADB" -s "$SERIAL" shell wm dismiss-keyguard
"$ADB" -s "$SERIAL" shell settings put global window_animation_scale 0
"$ADB" -s "$SERIAL" shell settings put global transition_animation_scale 0
"$ADB" -s "$SERIAL" shell settings put global animator_duration_scale 0
"$ADB" -s "$SERIAL" install "$APK"
"$ADB" -s "$SERIAL" install "$TEST_APK"
run_phase() {
  local phase="$1" log="$RUNNER_TEMP/gj-$1.log"
  # am instrument exit status alone is not reliable. Require custom PASS AND success code.
  timeout --signal=TERM --kill-after=5s 240s "$ADB" -s "$SERIAL" shell am instrument -w -r -e phase "$phase" "$TEST" | tee "$log"
  grep -Fq "GHJ_QA_PASS phase=$phase" "$log"
  grep -Eq '^INSTRUMENTATION_CODE: -1[[:space:]]*$' "$log"
  ! grep -Fq 'GHJ_QA_FAIL' "$log"
}
run_phase write
"$ADB" -s "$SERIAL" shell am force-stop "$PKG"
# Explicitly prove old application process no longer exists before reopening.
if "$ADB" -s "$SERIAL" shell pidof "$PKG" | grep -Eq '[0-9]'; then echo "Process did not stop"; exit 1; fi
run_phase read
echo "Android 13 real instrumentation stages passed, including force-stop and persistent journal reopen."
# Host-only fixed synthetic file checks. No shell pipes inside Android instrumentation.
# This ADB serial belongs solely to the fresh QA emulator validated above.
SAF_PATH=/sdcard/Download/ghj-r01-qa-boundary.json
saf_adb() {
  timeout --signal=TERM --kill-after=3s 15s "$ADB" -s "$SERIAL" shell "$1" | tr -d '\r'
}
saf_absent() {
  local where="$1" observed
  observed=$(saf_adb "if test -e '$SAF_PATH'; then echo EXISTS; else echo MISSING; fi")
  [[ "$observed" == MISSING ]] || { echo "SAF FAIL: fixed output not absent ($where)" >&2; return 1; }
  echo "SAF HOST PASS: fixed native output absent $where"
}
saf_facts() {
  local raw unused trailing line_path
  local -a lines
  raw=$(saf_adb "set -e; test -f '$SAF_PATH'; wc -c < '$SAF_PATH'; sha256sum '$SAF_PATH'")
  mapfile -t lines <<< "$raw"
  [[ ${#lines[@]} == 2 ]] || { echo "SAF FAIL: missing/malformed file metadata" >&2; return 1; }
  read -r SAF_BYTES unused <<< "${lines[0]}"
  [[ "$SAF_BYTES" =~ ^[0-9]+$ && -z "$unused" ]] || { echo "SAF FAIL: malformed byte count" >&2; return 1; }
  read -r SAF_SHA line_path trailing <<< "${lines[1]}"
  [[ "$SAF_SHA" =~ ^[0-9a-f]{64}$ && "$line_path" == "$SAF_PATH" && -z "$trailing" ]] || { echo "SAF FAIL: malformed digest metadata" >&2; return 1; }
}
saf_exact() {
  saf_facts
  [[ "$SAF_BYTES" == 16777216 && "$SAF_SHA" == "$SAF_EXPECTED" ]] || { echo "SAF FAIL: native file length/hash differs from exact Android compact serializer" >&2; return 1; }
  echo "SAF HOST PASS: exact native file bytes=16777216 SHA256=$SAF_SHA ($1)"
}
saf_phase() {
  local phase="$1" stopped
  saf_adb "am force-stop '$PKG'" >/dev/null
  stopped=$(saf_adb "if pidof '$PKG' >/dev/null; then echo RUNNING; else echo STOPPED; fi")
  [[ "$stopped" == STOPPED ]] || { echo "Process did not stop before $phase" >&2; return 1; }
  echo "SAF HOST: starting $phase"
  run_phase "$phase"
}
saf_absent "before cancellation"
saf_phase saf-cancel-export
saf_absent "after cancellation"
# Marker comes only from the actual Android serializer, not a host implementation.
mapfile -t expected_lines < <(tr -d '\r' < "$RUNNER_TEMP/gj-saf-cancel-export.log" | grep -E '^SAF_EXPECTED_SHA256=[0-9a-f]{64}$' || true)
[[ ${#expected_lines[@]} == 1 ]] || { echo "SAF FAIL: missing/ambiguous Android compact digest marker" >&2; exit 1; }
SAF_EXPECTED=${expected_lines[0]#SAF_EXPECTED_SHA256=}
saf_phase saf-export
saf_exact "exported"
saf_exact "before import"
saf_phase saf-import
saf_phase saf-reopen
saf_exact "before one-byte mutation"
[[ "$(saf_adb "printf ' ' >> '$SAF_PATH' && echo APPENDED")" == APPENDED ]] || { echo "SAF FAIL: synthetic one-byte append failed" >&2; exit 1; }
saf_facts
[[ "$SAF_BYTES" == 16777217 && "$SAF_SHA" != "$SAF_EXPECTED" ]] || { echo "SAF FAIL: input not exact cap+1" >&2; exit 1; }
echo "SAF HOST PASS: native oversize input bytes=16777217 after legal whitespace append"
saf_phase saf-reject
echo "Android 13 native DocumentsUI exact-cap export, cancellation, replacement, force-stop reopen and cap+1 rejection stages passed."
