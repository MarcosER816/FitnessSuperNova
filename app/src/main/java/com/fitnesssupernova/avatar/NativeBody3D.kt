package com.fitnesssupernova.avatar

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fitnesssupernova.data.Muscle
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.gl.BodyProps

/** [com.fitnesssupernova.gl.Body3D] drawn by the app's own renderer ([AvatarEngine]) instead of the WebView. */
@Composable
fun NativeBody3D(
    props: BodyProps,
    modifier: Modifier = Modifier,
    pickFilter: (Muscle) -> Boolean = { true },
    initialYaw: Float = 0f,
    onTap: (String?) -> Unit = {},
) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { AvatarEngine.warm(ctx); AvatarEngine.avatarChanged() }
    val status = AvatarEngine.status
    val holder = remember { arrayOfNulls<AvatarView>(1) }
    // the movement, as the page would get it
    val mot = remember(props.motion, props.motionKg, props.frameMotion) {
        props.motion?.let { b -> Mot.parse(com.fitnesssupernova.anim.AvatarMotion.json(b, "m${System.identityHashCode(b)}-${props.motionKg}-${props.frameMotion}", kg = props.motionKg, frame = props.frameMotion, snap = true)) }
    }
    Box(modifier.background(Color(props.background))) {
        AndroidView(
            modifier = Modifier.matchParentSize(),
            factory = { c -> AvatarView(c).also { holder[0] = it; it.initialYaw = initialYaw } },
        )
        SideEffect {
            val v = holder[0] ?: return@SideEffect
            v.onPick = { id ->
                val m = id?.let { MuscleCatalog.get(it) }?.takeIf(pickFilter)
                if (m != null) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onTap(m?.id)
            }
            if (status == AvatarEngine.Status.READY) { v.motion(mot); v.apply(props) }
        }
        when (status) {
            AvatarEngine.Status.READY -> {}
            AvatarEngine.Status.ERROR -> Text("3D body could not load: ${AvatarEngine.error}", color = Color.Gray, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center).padding(16.dp))
            else -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color(0x66FFFFFF))
        }
    }
}
