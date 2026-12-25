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
    if adb logcat -d -s Avatar:* | grep -q "avatar drawn\|native avatar failed"; then break; fi
    sleep 2
  done
  sleep 4
  adb exec-out screencap -p > "$out/$name.png"
  adb logcat -d > "$out/$name.log"
  grep -E " Avatar  :|AndroidRuntime|FATAL" "$out/$name.log" | head -40
}
shot anatomy --ez anatomy true
shot late --ez late true --es layer skin
shot status --ez status true --ef yaw 0
shot skin --es layer skin
shot fat --es layer fat
shot deep --ez deep true --ez anatomy true
shot chest --es group CHEST --es blink pecs
shot fem_skin --es layer skin --es body fem
shot fem_fat --es layer fat --es body fem
shot big --ez anatomy true --es body big --ef yaw 0
shot bench --es motion "Bench\ press"
shot squat --es motion Squat --es body fem --es layer skin
shot curl --es motion "Biceps\ curl" --ez anatomy true
shot pullup --es motion Pull-up
shot curl_effort --es motion "Biceps\ curl" --ez effort true
# movements with equipment on very different bodies, fitted to them and as the app planned them (nofit)
shot fit_pullup_tall --es motion Pull-up --es body tall --es layer skin
shot nofit_pullup_tall --es motion Pull-up --es body tall --es layer skin --ez nofit true
shot fit_pulldown_short --es motion "Lat\ pulldown" --es body short --es layer skin --ef yaw 1.2
shot nofit_pulldown_short --es motion "Lat\ pulldown" --es body short --es layer skin --ef yaw 1.2 --ez nofit true
shot fit_dips_short --es motion Dips --es body short --es layer skin
shot fit_legext_big --es motion "Leg\ extension" --es body big --es layer skin --ef yaw 1.2
shot nofit_legext_big --es motion "Leg\ extension" --es body big --es layer skin --ef yaw 1.2 --ez nofit true
# the camera counting reps: the emulator's virtual camera, the pose model on its CPU (must load and not crash)
adb shell pm grant com.fitnesssupernova android.permission.CAMERA
adb shell am force-stop com.fitnesssupernova; adb logcat -c
adb shell am start -W -n com.fitnesssupernova/.AvatarDemoActivity --ez camera true
sleep 30  # the camera opens and the pose model loads (no "avatar drawn" to wait for here)
adb exec-out screencap -p > "$out/camera.png"
adb logcat -d > "$out/camera.log"
grep -E "CameraReps|PoseTracker|tflite|mediapipe|UnsatisfiedLink|AndroidRuntime|FATAL" "$out/camera.log" | head -30
shot editor --es body fem --es editor "pose=Double\ biceps,tog=tPose"
shot editor_fat --es editor "body=Heavy,layer=fat"
# leave for the home screen and come back: the view must fill its space again
shot resume_before --es motion "Biceps\ curl" --ez effort true
adb shell input keyevent KEYCODE_HOME; sleep 3
adb shell am start -f 0x00020000 -n com.fitnesssupernova/.AvatarDemoActivity > /dev/null; sleep 6  # the same activity back to the front
adb exec-out screencap -p > "$out/resume_after.png"
adb logcat -d > "$out/resume_after.log"
