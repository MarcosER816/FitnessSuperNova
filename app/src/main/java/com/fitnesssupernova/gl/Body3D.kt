package com.fitnesssupernova.gl

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.fitnesssupernova.avatar.AvatarEngine
import com.fitnesssupernova.avatar.NativeAvatarEditor
import com.fitnesssupernova.avatar.NativeBody3D
import com.fitnesssupernova.data.AppColors
import com.fitnesssupernova.data.Muscle
import org.json.JSONObject

object Body3DConfig {
    /** false in JVM tests, where there is no OpenGL */
    @Volatile var enabled = true
}

/**
 * The user's avatar for every 3D view: drawn by the app's own OpenGL ES engine (avatar/AvatarEngine.kt), a port of the
 * avatar generator page (tools/muscle_generator, which stays the reference). The avatar the user shapes in the editor is
 * kept in the app's data.
 */
object Avatar {
    /** the user's avatar (JSON, as the editor saves it), and how to keep a new one */
    var load: () -> String? = { null }
    var save: (String) -> Unit = {}

    /** the avatar editor's state while the app draws its panel (avatar/AvatarEdit.kt), and its muscle and joint lists */
    var ed by mutableStateOf<JSONObject?>(null)
        private set
    var edCat by mutableStateOf<JSONObject?>(null)
        private set

    fun nativeState(state: String?) { ed = state?.let { JSONObject(it) } }
    fun nativeCatalog(catalog: String?) { edCat = catalog?.let { JSONObject(it) } }

    /** tests: shows the editor's panel with a given state (no OpenGL there) */
    fun preview(state: String?, catalog: String?) {
        ed = state?.let { JSONObject(it) }
        edCat = catalog?.let { JSONObject(it) }
    }

    /** runs one of the editor's controls: [arg] is a String, a number, a Map or null */
    fun ed(cmd: String, arg: Any? = null) { if (Body3DConfig.enabled) AvatarEngine.ed(cmd, arg) }
}

/**
 * The interactive 3D avatar. Drag to rotate, pinch to zoom, tap to pick a muscle.
 * When [props.focusGroup] changes the camera flies to that group.
 */
@Composable
fun Body3D(
    props: BodyProps,
    modifier: Modifier = Modifier,
    pickFilter: (Muscle) -> Boolean = { true },
    /** camera angle around the body on first show (0 = front, 0.6 ≈ three-quarter view) */
    initialYaw: Float = 0f,
    onTap: (String?) -> Unit = {},
) {
    if (!Body3DConfig.enabled) {
        // JVM tests have no OpenGL: show a stand-in
        Box(modifier.background(Color(0xFF1B1F2A)), contentAlignment = Alignment.Center) {
            Text("3D body" + (props.focusGroup?.let { " · ${it.label}" } ?: "") + (if (props.deep) " · deep" else "") +
                (if (props.layer != LAYER_MUSCLE) " · ${props.layer}" else "") + (if (props.effort) " · effort" else ""), color = Color.Gray)
        }
        return
    }
    NativeBody3D(props, modifier, pickFilter, initialYaw, onTap)
}

/** The avatar with the whole editor around it (build, pose, muscles, look), to shape one's own body. */
@Composable
fun AvatarEditor(modifier: Modifier = Modifier, colors: AppColors = AppColors()) {
    if (!Body3DConfig.enabled) {
        Box(modifier.background(Color(0xFF1B1F2A)), contentAlignment = Alignment.Center) { Text("Avatar editor", color = Color.Gray) }
        return
    }
    NativeAvatarEditor(modifier, colors.background.toInt(), colors.blue.toInt())
}
