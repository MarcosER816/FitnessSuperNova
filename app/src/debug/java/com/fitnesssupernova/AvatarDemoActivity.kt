package com.fitnesssupernova

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.avatar.AvatarEngine
import com.fitnesssupernova.avatar.NativeBody3D
import com.fitnesssupernova.data.MuscleGroup
import com.fitnesssupernova.gl.BodyProps

/**
 * The native avatar alone, set up from the intent (debug builds), so CI can take screenshots of it on an emulator:
 *   adb shell am start -n com.fitnesssupernova/.AvatarDemoActivity --es layer skin --ez deep true --es group CHEST --es blink bic
 *   (--es motion "Bench press": a movement of anim/Presets.kt, fitted to the body (--ez nofit true: as the app planned it);
 *   --es body fem|big|tall|short: another build; --ez camera true: the camera counting reps (camera/CameraReps.kt);
 *   --es editor "pose=Double biceps,tog=tPose": the avatar editor's figure, with these commands of its panel)
 */
class AvatarDemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val i = intent
        val props = BodyProps(
            layer = i.getStringExtra("layer") ?: "muscle",
            deep = i.getBooleanExtra("deep", false),
            focusGroup = i.getStringExtra("group")?.let { MuscleGroup.valueOf(it) },
            blink = i.getStringExtra("blink"),
            anatomy = i.getBooleanExtra("anatomy", false),
            effort = i.getBooleanExtra("effort", false),
            motion = i.getStringExtra("motion")?.let { com.fitnesssupernova.anim.Baker.bake(com.fitnesssupernova.anim.Presets.all.getValue(it), emptyMap()) },
            colors = if (i.getBooleanExtra("status", false)) mapOf("bic" to 0xFF22C55E.toInt(), "pecs" to 0xFFEF4444.toInt(), "pecc" to 0xFFEF4444.toInt(), "rect" to 0xFFF59E0B.toInt()) else emptyMap(),
        )
        val yaw = i.getFloatExtra("yaw", .6f)
        val editor = i.getStringExtra("editor")
        val camera = i.getBooleanExtra("camera", false)
        setContent {
            if (camera) com.fitnesssupernova.camera.CameraReps(com.fitnesssupernova.anim.Presets.all.getValue("Biceps curl"), target = 8, key = 0,
                modifier = Modifier.fillMaxSize(), height = 640.dp, onReps = { Log.i("Avatar", "camera reps $it") }, onClose = {})
            else if (editor != null) com.fitnesssupernova.avatar.NativeAvatarEditor(Modifier.fillMaxSize())
            else NativeBody3D(props, Modifier.fillMaxSize(), initialYaw = yaw, onTap = { Log.i("Avatar", "tap $it") })
        }
        editor?.split(',')?.filter { it.isNotBlank() }?.forEach { c ->
            val k = c.substringBefore('='); val v = c.substringAfter('=', "")
            AvatarEngine.ed(k, v.ifEmpty { null })
        }
        AvatarEngine.debug = true
        // a body to show: none (the standard one) or a preset
        val body = when (i.getStringExtra("body")) {
            "fem" -> """{"b":{"fem":1,"bust":60,"mass":40,"fat":25,"place":30,"fr":{"height":168,"shoulders":-10,"hips":20,"torso":0,"legs":10,"arms":0,"head":0},"reg":{"glutes":30}},"tone":0.55}"""
            "big" -> """{"b":{"fem":0,"mass":90,"fat":10,"place":0,"fr":{"height":190,"shoulders":50,"hips":0,"torso":0,"legs":0,"arms":0,"head":0},"reg":{"chest":60,"arms":70,"back":50}},"tone":0.15}"""
            "tall" -> """{"b":{"fem":0,"mass":65,"fat":14,"place":0,"fr":{"height":205,"shoulders":30,"hips":0,"torso":0,"legs":40,"arms":40,"head":0},"reg":{}}}"""
            "short" -> """{"b":{"fem":1,"bust":70,"mass":40,"fat":28,"place":40,"fr":{"height":150,"shoulders":-30,"hips":40,"torso":0,"legs":-40,"arms":-40,"head":0},"reg":{"glutes":40}},"tone":0.5}"""
            else -> null
        }
        AvatarEngine.avatarJson = { body }
        com.fitnesssupernova.avatar.MotionFit.enabled = !i.getBooleanExtra("nofit", false)
        // --ez late true: the engine starts after the view has its surface (the native engine switched on in Settings)
        if (i.getBooleanExtra("late", false)) window.decorView.postDelayed({ AvatarEngine.warm(this) }, 1500) else AvatarEngine.warm(this)
    }
}
