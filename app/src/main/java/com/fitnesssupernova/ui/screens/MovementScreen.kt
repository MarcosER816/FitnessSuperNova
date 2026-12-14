package com.fitnesssupernova.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.anim.Baked
import com.fitnesssupernova.anim.Baker
import com.fitnesssupernova.anim.MotionStore
import com.fitnesssupernova.anim.Presets
import com.fitnesssupernova.anim.Skeleton
import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.gl.Body3D
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.Route
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.Chip
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.PrimaryButton
import com.fitnesssupernova.ui.components.Screen
import com.fitnesssupernova.ui.components.SecondaryButton
import com.fitnesssupernova.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val JOINT_LABELS = linkedMapOf(
    "shoulder" to "Shoulder", "elbow" to "Elbow", "wrist" to "Wrist", "girdle" to "Shoulder blade",
    "hip" to "Hip", "knee" to "Knee", "ankle" to "Ankle", "waist" to "Lower back", "chest" to "Upper back", "neck" to "Neck",
)
private val SIDED = setOf("shoulder", "elbow", "wrist", "girdle", "hip", "knee", "ankle")

/**
 * Build an exercise's movement from poses: pick a joint, bend it with the sliders, add the next pose.
 * The posing and muscle stretch/contraction code runs here, while editing; saving bakes the loop once.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovementScreen(route: Route.ExerciseMovement) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val ctx = LocalContext.current.applicationContext
    val d = appData()
    val ex = d.exercise(route.exerciseId)
    if (ex == null) { Screen("Movement", onBack = { app.nav.pop() }) { Dim("This exercise was deleted.") }; return }
    if (!route.loaded) {
        route.loaded = true
        val m = ex.movement ?: Movement(listOf(emptyMap(), emptyMap()))
        route.keys.addAll(m.keys.ifEmpty { listOf(emptyMap()) })
        route.seconds = m.seconds
    }
    val sel = route.sel.coerceIn(0, route.keys.size - 1)
    val effort = remember(ex.strain) { Baker.effort(ex) }
    val colors = remember(ex.strain, p) { shareColors(p, ex) }

    // still preview of the pose being edited: posed right away (cheap); the loop is baked only when playing
    val still = remember(route.keys.toList(), sel) { Baker.still(route.keys[sel], effort) }
    var loop by remember { mutableStateOf<Baked?>(null) }
    LaunchedEffect(route.playing, route.keys.toList(), route.seconds) {
        loop = if (route.playing) withContext(Dispatchers.Default) { Baker.bake(Movement(route.keys.toList(), route.seconds), effort) } else null
    }

    Screen("Movement: ${ex.name}", onBack = { app.nav.pop() }) {
        Box(Modifier.fillMaxWidth().height(360.dp).clip(RoundedCornerShape(20.dp))) {
            Body3D(
                props = bodyProps(p, d).copy(colors = colors, dimOthers = true, motion = if (route.playing) loop ?: still else still),
                modifier = Modifier.fillMaxWidth().height(360.dp),
                initialYaw = 0.6f,
            )
            Chip(if (route.playing) "■ Stop" else "▶ Play", selected = route.playing, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                route.playing = !route.playing
            }
            Dim(if (route.playing) "Playing the loop · working muscles bulge" else "Editing pose ${sel + 1} of ${route.keys.size}",
                Modifier.align(Alignment.BottomCenter).padding(10.dp))
        }

        SectionTitle("Start from")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Presets.all.forEach { (name, m) ->
                Chip(name) {
                    route.keys.clear(); route.keys.addAll(m.keys.ifEmpty { listOf(emptyMap()) })
                    route.seconds = m.seconds; route.sel = 0
                }
            }
        }

        SectionTitle("Poses (the loop goes through them in order)")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            route.keys.indices.forEach { i -> Chip("Pose ${i + 1}", selected = i == sel) { route.sel = i; route.playing = false } }
            if (route.keys.size < 8) Chip("+ Copy as new pose", color = p.accent2) {
                route.keys.add(sel + 1, route.keys[sel]); route.sel = sel + 1; route.playing = false
            }
            if (route.keys.size > 1) Chip("Remove pose", color = p.danger) {
                route.keys.removeAt(sel); route.sel = (sel - 1).coerceAtLeast(0)
            }
        }

        SectionTitle("Joint")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JOINT_LABELS.forEach { (k, label) -> Chip(label, selected = route.joint == k) { route.joint = k } }
        }
        val joint = route.joint
        if (joint in SIDED) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("" to "Both sides", "L" to "Left", "R" to "Right").forEach { (s, label) ->
                Chip(label, selected = route.side == s, color = p.accent2) { route.side = s }
            }
        }
        val key = joint + if (joint in SIDED) route.side else ""
        val pose = route.keys[sel]
        CardBox(Modifier.fillMaxWidth()) {
            Skeleton.joints[joint]?.dofs?.forEach { dof ->
                val ax = dof.axis.toString()
                // a side shows its own value, or the value both sides share
                val v = pose[key]?.get(ax) ?: pose[joint]?.get(ax) ?: 0f
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(dof.label, color = p.text, modifier = Modifier.weight(1f))
                    Text("${v.roundToInt()}°", color = p.accent2, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = v.coerceIn(dof.min, dof.max),
                    onValueChange = { nv ->
                        val r = nv.roundToInt().toFloat()
                        val cur = route.keys[sel]
                        route.keys[sel] = cur + (key to ((cur[key] ?: emptyMap()) + (ax to r)))
                    },
                    valueRange = dof.min..dof.max,
                    colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Reset this joint", Modifier.weight(1f)) {
                    val cur = route.keys[sel]
                    route.keys[sel] = cur - key - (if (route.side.isEmpty()) setOf(joint + "L", joint + "R") else emptySet())
                }
                SecondaryButton("Reset pose", Modifier.weight(1f)) { route.keys[sel] = emptyMap() }
            }
        }

        SectionTitle("Speed")
        CardBox(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("One loop", color = p.text, modifier = Modifier.weight(1f))
                Text("${"%.1f".format(route.seconds)} s", color = p.accent2, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = route.seconds, onValueChange = { route.seconds = (it * 10).roundToInt() / 10f }, valueRange = 0.6f..6f,
                colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent),
            )
            Dim("Muscles bend with the joints: contracting muscles bulge, stretched ones flatten, and this exercise's working muscles bulge more.")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ex.movement != null) SecondaryButton("No movement", Modifier.weight(1f)) {
                app.repo.upsertExercise(ex.copy(movement = null)); MotionStore.delete(ctx, ex.id); app.nav.pop()
            }
            PrimaryButton("Save movement", Modifier.weight(1f)) {
                val saved = ex.copy(movement = Movement(route.keys.toList(), route.seconds))
                app.repo.upsertExercise(saved)
                // bake once now; from here on the app only plays the stored frames
                Thread { MotionStore.get(ctx, saved) }.start()
                app.nav.pop()
            }
        }
        Spacer8()
    }
}

@Composable
private fun Spacer8() = androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp).height(8.dp))

