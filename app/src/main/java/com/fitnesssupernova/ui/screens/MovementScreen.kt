package com.fitnesssupernova.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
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
import com.fitnesssupernova.anim.MovementGuide
import com.fitnesssupernova.anim.Presets
import com.fitnesssupernova.anim.Props
import com.fitnesssupernova.anim.Skeleton
import com.fitnesssupernova.data.Gear
import com.fitnesssupernova.engine.fmt1
import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.data.Transfer
import androidx.compose.material3.MaterialTheme
import com.fitnesssupernova.ui.components.Field
import com.fitnesssupernova.util.copyToClipboard
import com.fitnesssupernova.util.readClipboard
import com.fitnesssupernova.util.shareText
import com.fitnesssupernova.util.toast
import com.fitnesssupernova.data.SUPPORT_BENCH
import com.fitnesssupernova.data.SUPPORT_FEET
import com.fitnesssupernova.data.SUPPORT_FLOOR
import com.fitnesssupernova.data.SUPPORT_HANG
import com.fitnesssupernova.data.SUPPORT_DIP
import com.fitnesssupernova.data.SUPPORT_KNEES
import com.fitnesssupernova.data.SUPPORT_UPPER_BACK
import com.fitnesssupernova.data.SUPPORT_SEAT
import com.fitnesssupernova.gl.Body3D
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.ui.NoticeKind
import com.fitnesssupernova.ui.notify
import com.fitnesssupernova.ui.undoable
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.Route
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.Chip
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.Disclosure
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
        load(route, m)
    }
    val sel = route.sel.coerceIn(0, route.keys.size - 1)
    val effort = remember(ex.strain) { Baker.effort(ex) }
    val colors = remember(ex.strain, p) { shareColors(p, ex) }
    val meta = route.meta
    /** any change makes this the user's own movement (no longer kept in step with a ready-made one) */
    fun edit(f: (Movement) -> Movement) { route.meta = f(route.meta).copy(preset = null) }
    fun movement() = meta.copy(keys = route.keys.toList())

    // still preview of the pose being edited: posed right away (cheap); the loop is baked only when playing
    val rig = remember(meta, d.equipment) { Gear.rig(meta, d.equipment) }
    val still = remember(route.keys.toList(), sel, meta, rig) { Baker.still(route.keys[sel], effort, meta, rig) }
    var loop by remember { mutableStateOf<Baked?>(null) }
    LaunchedEffect(route.playing, route.keys.toList(), meta, rig) {
        loop = if (route.playing) withContext(Dispatchers.Default) { Baker.bake(movement(), effort, rig) } else null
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
            if (route.playing && loop == null) androidx.compose.material3.CircularProgressIndicator(
                Modifier.align(Alignment.Center).size(36.dp), color = p.accent2, strokeWidth = 3.dp,
            )
            Dim(if (route.playing && loop == null) "Building the animation…" else if (route.playing) "Playing the loop · working muscles bulge" else "Editing pose ${sel + 1} of ${route.keys.size}",
                Modifier.align(Alignment.BottomCenter).padding(10.dp))
        }

        // the ready-made movements: closed, with the one in use shown; open, a search over them
        CardBox(Modifier.fillMaxWidth()) {
            Disclosure("Start from a ready-made movement", value = meta.preset ?: "None", startOpen = meta.preset == null && route.keys.size <= 1) {
                var q by remember { mutableStateOf("") }
                Field("Search movements", q, { q = it })
                val found = Presets.all.keys.filter { q.isBlank() || it.contains(q.trim(), ignoreCase = true) }
                if (found.isEmpty()) Dim("No ready-made movement matches \"$q\".")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    found.forEach { name ->
                        Chip(name, selected = meta.preset == name) { load(route, Presets.all.getValue(name).copy(gear = meta.gear)); route.sel = 0 }
                    }
                }
            }
        }

        SectionTitle("Poses (the loop goes through them in order)")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            route.keys.indices.forEach { i -> Chip("Pose ${i + 1}", selected = i == sel) { route.sel = i; route.playing = false } }
            if (route.keys.size < 8) Chip("+ Copy as new pose", color = p.accent2) {
                route.keys.add(sel + 1, route.keys[sel]); route.sel = sel + 1; route.playing = false
                edit { it.copy(holds = it.holds.toMutableList().apply { add(sel + 1, it.holdTime(sel)) },
                    moves = it.moves.toMutableList().apply { add(sel + 1, it.moveTime(sel)) }) }
            }
            if (route.keys.size > 1) Chip("Remove pose", color = p.danger) {
                route.keys.removeAt(sel); route.sel = (sel - 1).coerceAtLeast(0)
                edit { it.copy(holds = it.holds.filterIndexed { i, _ -> i != sel }, moves = it.moves.filterIndexed { i, _ -> i != sel }) }
            }
        }

        SectionTitle("Body position")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SUPPORTS.forEach { (k, label) -> Chip(label, selected = meta.support == k) { edit { it.copy(support = k) } } }
        }
        CardBox(Modifier.fillMaxWidth()) {
            val tilt = route.keys[sel]["body"]?.get("x") ?: 0f
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Whole body tilt (this pose)", color = p.text, modifier = Modifier.weight(1f))
                Text("${tilt.roundToInt()}°", color = p.accent2, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = tilt, valueRange = -120f..120f,
                onValueChange = { nv ->
                    val cur = route.keys[sel]
                    route.keys[sel] = cur + ("body" to ((cur["body"] ?: emptyMap()) + ("x" to nv.roundToInt().toFloat())))
                    edit { it }
                },
                colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent),
            )
            Dim("90° = face down (push-up, plank), -90° = on the back (bench press, crunch). Standing movements keep their balance by themselves.")
        }

        SectionTitle("Equipment")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Props.labels.forEach { (k, label) ->
                Chip(label, selected = k in meta.props, color = p.accent2) {
                    edit { it.copy(props = if (k in it.props) it.props - k else it.props + k) }
                }
            }
        }
        // which of the user's own pieces each prop is (a bench's height, a cable's pulleys and ratio...)
        val kinds = meta.props.mapNotNull { prop -> Gear.kindFor(prop)?.let { prop to it } }
        if (kinds.isNotEmpty()) CardBox(Modifier.fillMaxWidth()) {
            kinds.forEach { (prop, kind) ->
                val mine = d.equipment.filter { it.kind == kind.id }
                val chosen = meta.gear[prop]?.takeIf { id -> mine.any { it.id == id } }
                Text(Props.labels[prop] ?: prop, color = p.text, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // choosing equipment keeps a ready-made movement ready-made: it is set up, not edited
                    Chip("Generic", selected = chosen == null) { route.meta = meta.copy(gear = meta.gear - prop) }
                    mine.forEach { e -> Chip(e.name, selected = chosen == e.id, color = p.accent2) { route.meta = meta.copy(gear = meta.gear + (prop to e.id)) } }
                    Chip("+ New ${kind.label.lowercase()}", color = p.accent) { app.nav.push(Route.EquipmentEdit(null, kind.id)) }
                }
                mine.firstOrNull { it.id == chosen }?.let { Dim(Gear.summary(it)) }
                Spacer8()
            }
            Dim("Set up your equipment in Settings → My equipment. The weight you log is turned into the load the body moves (dumbbells per hand, pulley ratio, bar not logged).")
        }

        SectionTitle("Timing of pose ${sel + 1}")
        CardBox(Modifier.fillMaxWidth()) {
            TimeSlider("Pause at this pose", meta.holdTime(sel), 0f..2f) { v ->
                edit { it.copy(holds = List(route.keys.size) { i -> if (i == sel) v else it.holdTime(i) }) }
            }
            if (route.keys.size > 1) TimeSlider("Time to the next pose", meta.moveTime(sel), .3f..4f) { v ->
                edit { it.copy(moves = List(route.keys.size) { i -> if (i == sel) v else it.moveTime(i) }) }
            }
            Dim("One loop: ${"%.1f".format(movement().loopSeconds)} s. Lift quickly (about 1 s) and lower slowly (about 2 s) for a controlled rep.")
        }

        SectionTitle("Best view")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VIEWS.forEach { (yaw, label) -> Chip(label, selected = (meta.viewYaw ?: .6f) == yaw) { edit { it.copy(viewYaw = yaw) } } }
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
                        edit { it }
                    },
                    valueRange = dof.min..dof.max,
                    colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Reset this joint", Modifier.weight(1f)) {
                    val cur = route.keys[sel]
                    route.keys[sel] = cur - key - (if (route.side.isEmpty()) setOf(joint + "L", joint + "R") else emptySet())
                    edit { it }
                }
                SecondaryButton("Reset pose", Modifier.weight(1f)) { route.keys[sel] = emptyMap(); edit { it } }
            }
        }

        Dim("Muscles bend with the joints: contracting muscles bulge, stretched ones flatten, and this exercise's working muscles bulge most, and light up, when fully contracted.")

        SectionTitle("Ask an AI to make it")
        CardBox(Modifier.fillMaxWidth()) {
            val prompt = remember(ex) { Transfer.movementPrompt(ex) }
            Dim("The prompt explains to any chat AI how this app's poses, joints, supports, equipment and timing work, with examples. Paste its answer here to load it into the editor, check it with Play, then save.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Copy prompt", Modifier.weight(1f)) { copyToClipboard(ctx, "Movement prompt", prompt) }
                SecondaryButton("Share prompt", Modifier.weight(1f)) { shareText(ctx, "Movement prompt", prompt) }
            }
            Chip(if (route.showPrompt) "Hide prompt" else "Show prompt", onClick = { route.showPrompt = !route.showPrompt })
            if (route.showPrompt) Text(prompt, color = p.textDim, style = MaterialTheme.typography.bodySmall)
            SecondaryButton("Paste from clipboard", Modifier.fillMaxWidth()) {
                val c = readClipboard(ctx)
                if (c.isNullOrBlank()) app.notify("The clipboard is empty: copy the AI's answer first", NoticeKind.WARN) else { route.aiText = c; route.aiError = null }
            }
            Field("Movement JSON from the AI", route.aiText, { route.aiText = it; route.aiError = null }, singleLine = false, minLines = 4, error = route.aiError)
            PrimaryButton("Load into the editor", Modifier.fillMaxWidth(), enabled = route.aiText.isNotBlank()) {
                try {
                    val c = MovementGuide.check(route.aiText)
                    load(route, c.movement.copy(gear = route.meta.gear))
                    route.sel = 0; route.playing = true
                    route.aiNotes = c.notes
                    app.notify("Loaded ${c.movement.keys.size} poses: check it, then save", NoticeKind.INFO)
                } catch (e: IllegalArgumentException) { route.aiError = e.message }
            }
            if (route.aiNotes.isNotEmpty()) Dim("Fixed while loading: " + route.aiNotes.take(8).joinToString("; ") + if (route.aiNotes.size > 8) "; …" else "")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ex.movement != null) SecondaryButton("No movement", Modifier.weight(1f)) {
                app.undoable("Movement removed from ${ex.name}") { app.repo.upsertExercise(ex.copy(movement = null)) }
                MotionStore.delete(ctx, ex.id); app.nav.pop()
            }
            PrimaryButton("Save movement", Modifier.weight(1f)) {
                val saved = ex.copy(movement = movement())
                val changed = saved.movement != ex.movement
                app.repo.upsertExercise(saved)
                // bake once now; from here on the app only plays the stored frames
                val rig = d.rig(saved)
                Thread { MotionStore.get(ctx, saved, rig) }.start()
                app.notify(if (changed) "Movement saved: ${route.keys.size} poses, ${fmt1(saved.movement!!.loopSeconds.toDouble())} s per rep" else "No changes to save", if (changed) NoticeKind.SUCCESS else NoticeKind.INFO)
                app.nav.pop()
            }
        }
        Spacer8()
    }
}

private val SUPPORTS = linkedMapOf(
    SUPPORT_FEET to "Standing", SUPPORT_BENCH to "Lying on a bench", SUPPORT_SEAT to "Seated",
    SUPPORT_FLOOR to "On the floor", SUPPORT_KNEES to "Kneeling", SUPPORT_HANG to "Hanging from a bar",
    SUPPORT_DIP to "Dip bars", SUPPORT_UPPER_BACK to "Upper back on a bench",
)
private val VIEWS = listOf(0f to "Front", .6f to "Three-quarter", 1.25f to "Side", 3.14f to "Back")

/** Puts a movement into the editor; pose timings are spelled out per pose so they can be edited one by one. */
private fun load(route: Route.ExerciseMovement, m: Movement) {
    route.keys.clear(); route.keys.addAll(m.keys.ifEmpty { listOf(emptyMap()) })
    val n = route.keys.size
    route.meta = m.copy(keys = emptyList(), holds = List(n) { m.holdTime(it) }, moves = List(n) { m.copy(keys = route.keys.toList()).moveTime(it) })
    route.seconds = m.seconds
}

@Composable
private fun TimeSlider(label: String, v: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = p.text, modifier = Modifier.weight(1f))
        Text("${"%.1f".format(v)} s", color = p.accent2, fontWeight = FontWeight.Bold)
    }
    Slider(
        value = v.coerceIn(range), onValueChange = { onChange((it * 10).roundToInt() / 10f) }, valueRange = range,
        colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent),
    )
}

@Composable
private fun Spacer8() = androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp).height(8.dp))

