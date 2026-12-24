package com.fitnesssupernova

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.fitnesssupernova.avatar.AvatarEngine
import com.fitnesssupernova.avatar.NativeBody3D
import com.fitnesssupernova.data.MuscleGroup
import com.fitnesssupernova.gl.BodyProps

/**
 * The native avatar alone, set up from the intent (debug builds), so CI can take screenshots of it on an emulator:
 *   adb shell am start -n com.fitnesssupernova/.AvatarDemoActivity --es layer skin --ez deep true --es group CHEST --es blink bic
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
            colors = if (i.getBooleanExtra("status", false)) mapOf("bic" to 0xFF22C55E.toInt(), "pecs" to 0xFFEF4444.toInt(), "pecc" to 0xFFEF4444.toInt(), "rect" to 0xFFF59E0B.toInt()) else emptyMap(),
        )
        val yaw = i.getFloatExtra("yaw", .6f)
        setContent {
            NativeBody3D(props, Modifier.fillMaxSize(), initialYaw = yaw, onTap = { Log.i("Avatar", "tap $it") })
        }
        AvatarEngine.debug = true
        AvatarEngine.warm(this)
    }
}
