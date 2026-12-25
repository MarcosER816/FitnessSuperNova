package com.fitnesssupernova.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnesssupernova.data.Gear
import com.fitnesssupernova.engine.fmt1
import com.fitnesssupernova.engine.fmtW
import com.fitnesssupernova.ui.AppState
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.ui.NoticeKind
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.Phase
import com.fitnesssupernova.ui.Route
import com.fitnesssupernova.ui.Workout
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.Chip
import com.fitnesssupernova.ui.components.ConfirmDialog
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.PrimaryButton
import com.fitnesssupernova.ui.components.Screen
import com.fitnesssupernova.ui.components.SecondaryButton
import com.fitnesssupernova.ui.components.Stepper
import com.fitnesssupernova.ui.components.rememberHaptic
import com.fitnesssupernova.util.fmtDuration
import kotlinx.coroutines.delay

fun endWorkout(app: AppState) {
    val w = app.workout
    val s = w?.toSession()
    app.workout = null
    if (s == null) app.nav.pop() else app.nav.replace(Route.Summary(s))
}

@Composable
fun PlayScreen() {
    val app = LocalApp.current
    val p = LocalPalette.current
    // keep showing the workout while the screen animates out after it ended
    val held = remember { mutableStateOf(app.workout) }
    if (app.workout != null) held.value = app.workout
    val w = app.workout ?: held.value
    var confirmEnd by remember { mutableStateOf(false) }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { confirmEnd = true }
    if (w == null || w.items.isEmpty()) {
        Screen("Workout", onBack = { app.nav.pop() }) { Dim("No workout is running.") }
        return
    }
    val ex = w.exercise()
    // a new best gets a moment of its own; without rest timer the set's feedback goes by as a message
    LaunchedEffect(w.feedback) {
        val f = w.feedback ?: return@LaunchedEffect
        if (f.record != null) app.notices.show(f.record, NoticeKind.RECORD)
        else if (!w.restEnabled) app.notices.show(f.title + (f.lines.firstOrNull()?.let { " · $it" } ?: ""), if (f.good) NoticeKind.SUCCESS else NoticeKind.INFO)
    }
    Screen(
        "Exercise ${w.index + 1} of ${w.items.size}",
        actions = { Chip("End", color = p.danger, selected = true, onClick = { confirmEnd = true }) },
    ) {
        Dim(w.routine.title)
        LinearProgressIndicator(
            progress = { (w.index + if (w.phase is Phase.Finished) 1f else 0f) / w.items.size },
            modifier = Modifier.fillMaxWidth().height(6.dp), color = p.accent, trackColor = p.surfaceHigh, strokeCap = StrokeCap.Round,
        )
        Text(ex.name, color = p.text, style = MaterialTheme.typography.headlineMedium)
        // the exercise's animation while doing it: follow-along with rep counting for lifts, a loop for cardio
        when (val ph = w.phase) {
            is Phase.Lift -> {
                val plan = w.item.sets.getOrNull(ph.set) ?: w.item.sets.lastOrNull()
                val setKey = "${w.index}/${ph.set}/${ph.side}"
                if (w.camera && !ex.type.timed) com.fitnesssupernova.camera.CameraReps(
                    remember(ex) { com.fitnesssupernova.anim.RepCoach.shown(ex)?.first?.movement }, target = plan?.reps ?: w.reps, key = setKey,
                    precise = appData().prefs.cameraPrecise, onPrecise = { on -> app.repo.setPrefs(app.repo.value.prefs.copy(cameraPrecise = on)) },
                    onReps = { n -> w.reps = n }, onClose = { w.camera = false },
                )
                else FollowAlong(ex, target = plan?.reps ?: w.reps, key = setKey, weight = w.weight) { n -> w.reps = n }
            }
            is Phase.Cardio -> FollowAlong(ex, target = null, key = "cardio${w.index}", height = 220.dp)
            is Phase.Rest -> ph.upNext?.let { i ->
                val next = w.exercise(i)
                Text("Up next: ${next.name}", color = p.textDim, style = MaterialTheme.typography.titleMedium)
                FollowAlong(next, target = null, key = "next$i", height = 200.dp)
            }
            else -> {}
        }
        AnimatedContent(
            targetState = w.phase,
            contentKey = { it::class.simpleName + (it as? Phase.Lift)?.let { l -> "${l.set}${l.side}" }.orEmpty() + w.index },
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() },
            label = "phase",
        ) { phase ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (phase) {
                    is Phase.Lift -> LiftRunner(w, phase)
                    is Phase.Rest -> RestRunner(w, phase)
                    is Phase.AskMore -> AskMore(w)
                    is Phase.Cardio -> CardioRunner(w)
                    is Phase.Finished -> {
                        CardBox(Modifier.fillMaxWidth(), border = p.ok) {
                            Text("Workout complete 🎉", color = p.text, style = MaterialTheme.typography.titleLarge)
                            Dim("Review your sets and tell the app where you reached failure.")
                        }
                        PrimaryButton("Finish and see summary", Modifier.fillMaxWidth()) { endWorkout(app) }
                    }
                }
            }
        }
        if (w.phase !is Phase.Finished && w.phase !is Phase.Rest) {
            SecondaryButton(if (w.index + 1 < w.items.size) "Skip to next exercise" else "Skip this exercise", Modifier.fillMaxWidth()) { w.skipExercise() }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Rest timer", color = p.textDim, modifier = Modifier.weight(1f))
            Chip(if (w.restEnabled) "On" else "Off", selected = w.restEnabled, onClick = { w.restEnabled = !w.restEnabled })
        }
    }
    if (confirmEnd) ConfirmDialog(
        "End routine?",
        "Sets you've completed so far are kept and go to the summary.",
        confirm = "End routine",
        onConfirm = { confirmEnd = false; endWorkout(app) },
        onDismiss = { confirmEnd = false },
    )
}

@Composable
private fun LiftRunner(w: Workout, phase: Phase.Lift) {
    val p = LocalPalette.current
    val haptic = rememberHaptic()
    val step = LocalApp.current.repo.value.weightStep(w.exercise())
    val plan = w.item.sets.getOrNull(phase.set) ?: w.item.sets.lastOrNull()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Set ${phase.set + 1}/${w.totalSets()}", color = p.text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (phase.side != null) Chip(w.sideName(phase.side), selected = true, color = p.accent2)
    }
    val d = appData()
    val ex = w.exercise()
    if (ex.type.timed) { HoldRunner(w, phase, plan?.reps); return }
    if (plan != null) Dim("Plan: ${plan.reps} × ${fmtW(plan.weight)}" + if (phase.side != null) " · each side, non-dominant first" else "")
    val last = remember(ex.id, phase) { Engine.lastEntry(d, ex.id, w.start)?.second?.sets?.filter { it.side == phase.side }?.getOrNull(phase.set) }
    if (last != null) Dim("Last time: ${last.reps} × ${fmtW(last.weight)}", color = p.accent2)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stepper("Reps", "${w.reps}", { w.reps = (w.reps + 1).coerceAtMost(200) }, { w.reps = (w.reps - 1).coerceAtLeast(0) }, Modifier.weight(1f), big = true)
        Stepper("Weight (kg) · ±${fmt1(step)}", if (w.weight <= 0) "BW" else fmt1(w.weight), { w.weight = Gear.stepUp(w.weight, step) },
            { w.weight = Gear.stepDown(w.weight, step) }, Modifier.weight(1f), big = true)
    }
    if (!w.camera) SecondaryButton("📷 Count my reps with the camera", Modifier.fillMaxWidth()) { haptic(false); w.camera = true; w.reps = 0 }
    PrimaryButton("Set done", Modifier.fillMaxWidth()) { haptic(true); w.setDone() }
}

/** A stretch: the set's reps are the seconds to hold; a countdown finishes the set by itself. */
@Composable
private fun HoldRunner(w: Workout, phase: Phase.Lift, planned: Int?) {
    val p = LocalPalette.current
    val haptic = rememberHaptic()
    var left by remember(phase) { mutableStateOf<Int?>(null) }
    if (planned != null) Dim("Plan: hold ${planned} s" + if (phase.side != null) " · each side, non-dominant first" else "")
    val cur = left
    if (cur == null) {
        Stepper("Seconds", "${w.reps}", { w.reps = (w.reps + 5).coerceAtMost(180) }, { w.reps = (w.reps - 5).coerceAtLeast(5) }, Modifier.fillMaxWidth(), big = true)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Done", Modifier.weight(1f)) { haptic(true); w.setDone() }
            PrimaryButton("Start ${w.reps} s hold", Modifier.weight(1f)) { haptic(false); left = w.reps }
        }
    } else {
        LaunchedEffect(phase, cur) {
            if (cur <= 0) { haptic(true); w.setDone() } else { kotlinx.coroutines.delay(1000); left = cur - 1 }
        }
        Text("$cur s", color = p.text, fontWeight = FontWeight.Black, fontSize = 56.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        LinearProgressIndicator(progress = { 1f - cur / w.reps.coerceAtLeast(1).toFloat() }, modifier = Modifier.fillMaxWidth())
        Dim("Breathe out and relax into the stretch. No bouncing.")
        SecondaryButton("Stop and save ${w.reps - cur} s", Modifier.fillMaxWidth()) { w.reps = (w.reps - cur).coerceAtLeast(1); left = null; haptic(true); w.setDone() }
    }
}

@Composable
private fun AskMore(w: Workout) {
    val p = LocalPalette.current
    SetFeedbackCard(w)
    CardBox(Modifier.fillMaxWidth()) {
        Text("Add one more set?", color = p.text, style = MaterialTheme.typography.titleLarge)
        Dim("All ${w.totalSets()} planned sets of ${w.exercise().name} are done.")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton("Yes, one more", Modifier.weight(1f)) { w.addSet() }
        PrimaryButton(if (w.index + 1 < w.items.size) "No, next exercise" else "No, finish", Modifier.weight(1f)) { w.nextExercise() }
    }
}

@Composable
private fun RestRunner(w: Workout, phase: Phase.Rest) {
    val p = LocalPalette.current
    val haptic = rememberHaptic()
    var total by remember(phase) { mutableIntStateOf(phase.total) }
    var left by remember(phase) { mutableIntStateOf(phase.total) }
    LaunchedEffect(phase) {
        while (left > 0) { delay(1000); left-- }
        haptic(true)
        w.skipRest()
    }
    SetFeedbackCard(w)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Rest", color = p.textDim, style = MaterialTheme.typography.titleMedium)
        Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            val frac = if (total > 0) left.toFloat() / total else 0f
            Canvas(Modifier.size(200.dp)) {
                val sw = 12.dp.toPx()
                drawArc(p.surfaceHigh, 0f, 360f, false, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), style = Stroke(sw))
                drawArc(p.accent2, -90f, 360f * frac, false, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
            }
            Text(fmtDuration(left), color = p.text, fontSize = 44.sp, fontWeight = FontWeight.Black)
        }
        Text(phase.reason, color = p.textDim, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
        Text(phase.label, color = p.text, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("+30 s", Modifier.weight(1f)) { left += 30; total += 30 }
            PrimaryButton("Skip rest", Modifier.weight(1f)) { w.skipRest() }
        }
    }
}

@Composable
private fun CardioRunner(w: Workout) {
    val p = LocalPalette.current
    val haptic = rememberHaptic()
    LaunchedEffect(w.cardioRunning) {
        while (w.cardioRunning) {
            delay(1000)
            w.cardioElapsed++
            if (w.cardioElapsed == w.cardioTarget) haptic(true)
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(fmtDuration(w.cardioElapsed), color = if (w.cardioElapsed >= w.cardioTarget) p.ok else p.text, fontSize = 56.sp, fontWeight = FontWeight.Black)
        Dim("Target ${fmtDuration(w.cardioTarget)}" + if (w.cardioElapsed >= w.cardioTarget) " · reached!" else "")
        LinearProgressIndicator(
            progress = { (w.cardioElapsed.toFloat() / w.cardioTarget.coerceAtLeast(1)).coerceAtMost(1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp), color = p.accent2, trackColor = p.surfaceHigh, strokeCap = StrokeCap.Round,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(when { w.cardioRunning -> "Pause"; w.cardioElapsed > 0 -> "Resume"; else -> "Start" }, Modifier.weight(1f),
                color = if (w.cardioRunning) p.warn else p.accent) { haptic(false); w.cardioRunning = !w.cardioRunning }
            SecondaryButton("+1 min", Modifier.weight(0.6f)) { w.cardioTarget += 60 }
            SecondaryButton("+5 min", Modifier.weight(0.6f)) { w.cardioTarget += 300 }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stepper("Mean intensity", fmt1(w.intensity), { w.intensity = (w.intensity + 0.5).coerceAtMost(10.0) },
            { w.intensity = (w.intensity - 0.5).coerceAtLeast(1.0) }, Modifier.weight(1f))
        val k = w.kmh
        if (k != null) Stepper("km/h", fmt1(k), { w.kmh = k + 0.5 }, { w.kmh = (k - 0.5).coerceAtLeast(0.5) }, Modifier.weight(1f))
        else Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Chip("Track km/h", onClick = { w.kmh = 8.0 }) }
    }
    Spacer(Modifier.height(4.dp))
    PrimaryButton("Done", Modifier.fillMaxWidth(), color = p.ok) { haptic(true); w.cardioDone() }
}

/** How the set that was just logged went, with a way to take it back if it was logged by mistake. */
@Composable
private fun SetFeedbackCard(w: Workout) {
    val p = LocalPalette.current
    val f = w.feedback ?: return
    val color = when { f.record != null -> p.warn; f.good -> p.ok; else -> p.accent2 }
    CardBox(Modifier.fillMaxWidth(), border = color.copy(alpha = .6f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text((if (f.record != null) "🏆 " else if (f.good) "✓ " else "") + f.title, color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (w.canUndo) Chip("Undo set", color = p.danger, onClick = { w.undoLastSet() })
        }
        f.record?.let { Text(it, color = p.warn, style = MaterialTheme.typography.bodyMedium) }
        f.lines.forEach { Dim(it) }
    }
}
