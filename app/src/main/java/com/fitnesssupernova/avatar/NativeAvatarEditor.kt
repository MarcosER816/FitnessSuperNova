package com.fitnesssupernova.avatar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * The avatar editor's figure on the app's own engine: the user's avatar, posed and flexed by the panel under it
 * (ui/screens/AvatarScreen.kt, through gl/Avatar.ed), with the joint dots to drag when "Show joints" is on.
 */
@Composable
fun NativeAvatarEditor(modifier: Modifier = Modifier, background: Int = 0xFF0E1016.toInt(), dotColor: Int = 0xFF4F8CFF.toInt()) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { AvatarEngine.warm(ctx) }
    val status = AvatarEngine.status
    val holder = remember { arrayOfNulls<AvatarView>(1) }
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) { onDispose { holder[0]?.onDots = null } }
    Box(modifier.background(Color(background))) {
        AndroidView(
            modifier = Modifier.matchParentSize(),
            factory = { c ->
                AvatarView(c).also { v ->
                    v.editor = true
                    v.initialYaw = .5f
                    v.onPick = { id -> AvatarEngine.ed("pick", id) }
                    v.onDots = { tick++ }
                    holder[0] = v
                }
            },
        )
        // the joint dots over the figure (the view itself takes the touches)
        Canvas(Modifier.matchParentSize()) {
            @Suppress("UNUSED_EXPRESSION") tick
            val v = holder[0] ?: return@Canvas
            val d = v.dots ?: return@Canvas
            val bones = v.dotBones
            for (k in 0 until d.size / 2) {
                if (d[k * 2] < 0) continue
                val c = Offset(d[k * 2] * size.width, d[k * 2 + 1] * size.height)
                val on = bones.getOrNull(k) == v.dotSel
                drawCircle(Color(dotColor).copy(alpha = if (on) .95f else .55f), radius = (if (on) 8 else 6).dp.toPx(), center = c)
                drawCircle(Color.White.copy(alpha = .8f), radius = (if (on) 8 else 6).dp.toPx(), center = c, style = Stroke(1.5.dp.toPx()))
            }
        }
        when (status) {
            AvatarEngine.Status.READY -> {}
            AvatarEngine.Status.ERROR -> Text("3D body could not load: ${AvatarEngine.error}", color = Color.Gray, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center).padding(16.dp))
            else -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color(0x66FFFFFF))
        }
    }
}
