#!/usr/bin/env bash
# Runs the production panel composables on a disposable, accelerated CI device.
set -euo pipefail

: "${ANDROID_HOME:?Android SDK is required}"
: "${RUNNER_TEMP:?Use a disposable CI runner}"

evidence="$PWD/dist/evidence/panel-ui"
mkdir -p "$evidence"
sdk_bin="$ANDROID_HOME/cmdline-tools/latest/bin"
if [ ! -x "$sdk_bin/sdkmanager" ]; then
  for candidate in "$ANDROID_HOME"/cmdline-tools/*/bin; do
    if [ -x "$candidate/sdkmanager" ]; then sdk_bin="$candidate"; fi
  done
fi
test -x "$sdk_bin/sdkmanager"
export PATH="$sdk_bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
export ANDROID_AVD_HOME="$RUNNER_TEMP/guitu-panel-avd"
export ANDROID_SERIAL=emulator-5554

test -e /dev/kvm
sudo chown "$(id -u)" /dev/kvm
if ! dpkg-query -W -f='${Status}' libpulse0 2>/dev/null | grep -q 'install ok installed'; then
  timeout 180 sudo apt-get update -qq
  timeout 180 sudo apt-get install -y --no-install-recommends libpulse0
fi
if [ ! -x "$ANDROID_HOME/emulator/emulator" ]; then
  timeout 480 sdkmanager --install emulator
fi
image='system-images;android-35;google_apis;x86_64'
timeout 480 sdkmanager --install "$image"
mkdir -p "$ANDROID_AVD_HOME"
printf 'no\n' | avdmanager create avd -n guitu-panel-ui -k "$image"
printf '\nhw.lcd.width=720\nhw.lcd.height=1440\nhw.lcd.density=320\nhw.mainKeys=no\ndisk.dataPartition.size=4G\n' >> "$ANDROID_AVD_HOME/guitu-panel-ui.avd/config.ini"
emulator -version > "$evidence/emulator-version.txt"
emulator -accel-check > "$evidence/acceleration.txt"
adb start-server
# Emulator 37.3.10 crashes with SwiftShader during the scrolling glass tests.
emulator -avd guitu-panel-ui -port 5554 -accel on -memory 2048 -cores 2 \
  -no-window -no-audio -no-snapshot -no-boot-anim -gpu lavapipe \
  -camera-back none -camera-front none > "$evidence/emulator.log" 2>&1 &
emulator_pid=$!
cleanup() {
  timeout 12 adb logcat -d -t 5000 AndroidRuntime:E TestRunner:I "*:S" > "$evidence/logcat.txt" 2>&1 || true
  timeout 8 adb emu kill > /dev/null 2>&1 || true
  kill "$emulator_pid" 2>/dev/null || true
}
trap cleanup EXIT
timeout 240 adb wait-for-device
python3 - <<'PY'
import subprocess, time
deadline = time.monotonic() + 240
while time.monotonic() < deadline:
    result = subprocess.run(['adb', 'shell', 'getprop', 'sys.boot_completed'],
                            capture_output=True, text=True, timeout=15)
    if result.stdout.strip() == '1':
        break
    time.sleep(3)
else:
    raise SystemExit('Panel UI emulator did not complete boot')
PY
adb shell getprop ro.build.version.sdk > "$evidence/api.txt"
adb shell getprop ro.product.cpu.abilist > "$evidence/abis.txt"
# The shipped application is ARM64; require the image's native bridge explicitly.
grep -q 'arm64-v8a' "$evidence/abis.txt"
adb shell input keyevent 82
adb shell settings put system font_scale 1.0
adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
adb logcat -c
result=0
bash gradlew :app:connectedDebugAndroidTest -PuiInstrumentation=true \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.limbuszhcn.PanelViewportRegressionTest,com.example.limbuszhcn.update.PlayPatchDeviceTest,com.example.limbuszhcn.GameOrientationDeviceTest \
  --max-workers=2 -Dorg.gradle.jvmargs='-Xmx3g -Dfile.encoding=UTF-8' \
  -Pkotlin.compiler.execution.strategy=in-process 2>&1 | tee "$evidence/gradle.txt" || result=$?

# Preserve synthetic panel fixtures and evidence of system alarm delivery.
screenshots="$evidence/screenshots"
mkdir -p "$screenshots"
output=app/build/outputs/connected_android_test_additional_output
if [ -d "$output" ]; then
  find "$output" -type f \( -path '*/panel-screenshots/*.png' -o -path '*/panel-screenshots/stamina-delivery.txt' \) \
    -exec cp -t "$screenshots" {} +
fi
if [ "$result" -ne 0 ]; then exit "$result"; fi
grep -Fx 'alarm' "$screenshots/stamina-delivery.txt"
for frame in migration-import translation-start translation-end translation-retry app-update stamina-reminder game-local-import game-play-update \
             header-rest header-drag fade-start fade-first-pixel fade-half fade-full fade-return \
             button-stripe button-clear rows-full glass-contrast glass-face top-blur; do
  test -s "$screenshots/$frame.png" || { echo "Missing panel screenshot: $frame"; exit 1; }
done
