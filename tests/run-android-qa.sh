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
cleanup() {
  "$ADB" -s "$SERIAL" emu kill >/dev/null 2>&1 || true
  kill "$EMU_PID" >/dev/null 2>&1 || true
  wait "$EMU_PID" >/dev/null 2>&1 || true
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
  timeout 240 "$ADB" -s "$SERIAL" shell am instrument -w -r -e phase "$phase" "$TEST" | tee "$log"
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
