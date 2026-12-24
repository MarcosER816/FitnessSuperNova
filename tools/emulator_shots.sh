#!/bin/bash
# Screenshots of the native avatar (debug AvatarDemoActivity) on a running emulator; CI runs it (.github/workflows/build.yml).
#   tools/emulator_shots.sh app-debug.apk out-dir
apk=$1; out=${2:-avatar-native}
mkdir -p "$out"
adb install -r "$apk" || exit 1
shot() {
  name=$1; shift
  adb shell am force-stop com.fitnesssupernova
  adb logcat -c
  adb shell am start -W -n com.fitnesssupernova/.AvatarDemoActivity "$@"
  for i in $(seq 1 90); do
    if adb logcat -d -s Avatar:* | grep -q "native avatar ready\|native avatar failed"; then break; fi
    sleep 2
  done
  sleep 6
  adb exec-out screencap -p > "$out/$name.png"
  adb logcat -d > "$out/$name.log"
  grep -E "Avatar|AndroidRuntime|FATAL|GLES|EGL" "$out/$name.log" | head -40
}
shot anatomy --ez anatomy true
shot status --ez status true --ef yaw 0
shot skin --es layer skin
shot fat --es layer fat
shot deep --ez deep true --ez anatomy true
shot chest --es group CHEST --es blink pecs
