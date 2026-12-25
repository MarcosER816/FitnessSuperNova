package com.fitnesssupernova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnesssupernova.anim.RepCoach
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.engine.fmt1
import com.fitnesssupernova.gl.Body3D
import com.fitnesssupernova.gl.MotionClock
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.Chip
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.rememberHaptic
import kotlinx.coroutines.delay

private enum class Mode { DEMO, COUNTDOWN, COUNTING, PAUSED, DONE }

/**
 * The exercise's animation while the user does it. It loops as a demo until "Follow along": then a 3-2-1
 * countdown, and the body does the reps at the movement's tempo while the screen counts them and says
 * what to do now (lift, lower, hold). It stops on the last rep and hands the count back through [onReps].
 * Exercises without a movement of their own show a matching ready-made one, marked as an example.
 * [target] null: no counting (cardio, or a preview).
 */
@Composable
fun FollowAlong(
    ex: Exercise, target: Int?, key: Any, modifier: Modifier = Modifier, height: Dp = 280.dp,
    /** the weight logged for the set: the avatar lifts what it turns into (the user's equipment) */
    weight: Double? = null,
    onReps: (Int) -> Unit = {},
) {
    val p = LocalPalette.current
    val d = appData()
    val haptic = rememberHaptic()
    val shown = remember(ex) { RepCoach.shown(ex) }
    if (shown == null) {
        CardBox(modifier.fillMaxWidth()) {
            Dim("No animation for ${ex.name} yet: add one in the exercise's movement editor, or ask an AI to make it there.")
        }
        return
    }
    val (shownEx, example) = shown
    val m = shownEx.movement!!
    val motion = rememberMotion(shownEx)
    val colors = remember(ex.strain, p) { shareColors(p, ex) }
    val clock = remember(key) { MotionClock().also { it.play() } }
    val plan = remember(m, ex.strain, motion) { RepCoach.plan(m, ex, motion?.seconds?.toDouble() ?: m.loopSeconds.toDouble()) }
    var mode by remember(key) { mutableStateOf(Mode.DEMO) }
    var countdown by remember(key) { mutableIntStateOf(3) }
    var t by remember(key) { mutableDoubleStateOf(0.0) }
    val report = rememberUpdatedState(onReps)
    val counts = target != null && target > 0 && m.keys.size > 1

    // follow the clock a few times a second: rep count, ticks, stop on the last rep
    LaunchedEffect(key, mode) {
        var lastRep = plan.at(clock.now()).reps
        while (true) {
            t = clock.now()
            if (mode == Mode.COUNTING && counts) {
                val now = plan.at(t)
                if (now.reps != lastRep) { lastRep = now.reps; haptic(now.reps >= target!!) }
                if (now.reps >= target!!) {
                    clock.pause(); clock.seek(target * plan.loop); t = clock.now()
                    mode = Mode.DONE; report.value(target)
                    break
                }
            }
            delay(50)
        }
    }
    LaunchedEffect(key, mode) {
        if (mode != Mode.COUNTDOWN) return@LaunchedEffect
        clock.pause(); clock.seek(0.0)
        for (i in 3 downTo 1) { countdown = i; haptic(false); delay(1000) }
        haptic(true)
        clock.play(); mode = Mode.COUNTING
    }

    val now = plan.at(t)
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(18.dp))) {
        Body3D(
            props = bodyProps(p, d).copy(colors = colors, dimOthers = true, motion = motion, clock = clock,
                motionKg = weight?.takeIf { it > 0 }?.let { w -> d.rig(ex).let { r -> w * r.loadFactor + r.loadExtra } }),
            modifier = Modifier.fillMaxWidth().height(height),
            initialYaw = 0.6f,
        )
        // rep count, top left
        if (counts && mode != Mode.DEMO) Column(Modifier.align(Alignment.TopStart).padding(12.dp)) {
            val shownRep = if (mode == Mode.DONE) target!! else (now.reps + if (mode == Mode.COUNTDOWN) 0 else 1).coerceIn(0, target!!)
            Text(if (mode == Mode.DONE) "✓ $target reps" else "Rep $shownRep / $target", color = if (mode == Mode.DONE) p.ok else p.text,
                fontSize = 26.sp, fontWeight = FontWeight.Black)
            if (mode == Mode.PAUSED) Dim("Paused at ${now.reps} rep${if (now.reps == 1) "" else "s"}")
        } else if (example != null) Pill("Example: $example", p.textDim, Modifier.align(Alignment.TopStart).padding(10.dp))
        // controls, top right
        Row(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (counts) when (mode) {
                Mode.DEMO -> Chip("▶ Follow along", selected = true, color = p.accent) { mode = Mode.COUNTDOWN }
                Mode.COUNTDOWN -> Chip("Cancel") { clock.play(); mode = Mode.DEMO }
                Mode.COUNTING -> Chip("❚❚ Pause", selected = true, color = p.accent2) {
                    clock.pause(); mode = Mode.PAUSED; if (now.reps > 0) report.value(now.reps)
                }
                Mode.PAUSED -> {
                    Chip("↺") { mode = Mode.COUNTDOWN }
                    Chip("▶ Resume", selected = true, color = p.accent) { clock.play(); mode = Mode.COUNTING }
                }
                Mode.DONE -> Chip("↺ Again") { mode = Mode.COUNTDOWN }
            } else Chip(if (clock.running) "❚❚" else "▶") { if (clock.running) clock.pause() else clock.play(); t = clock.now() }
        }
        // 3-2-1
        if (mode == Mode.COUNTDOWN) Text("$countdown", Modifier.align(Alignment.Center), color = p.text, fontSize = 88.sp, fontWeight = FontWeight.Black)
        // what to do now, and where in the rep
        if (mode != Mode.COUNTDOWN) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val s = now.segment
            val c = kindColor(s.kind)
            if (mode == Mode.DONE) Pill("Set complete: tap Set done", p.ok)
            else if (m.keys.size > 1) Pill("${s.kind.arrow} ${s.kind.label} · ${fmt1(Math.round((s.end - s.start) * 10) / 10.0)} s", c)
            if (m.keys.size > 1 && mode != Mode.DONE) LinearProgressIndicator(
                progress = { now.repFraction.toFloat() },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(5.dp), color = c, trackColor = p.surfaceHigh,
                strokeCap = StrokeCap.Round,
            )
        }
    }
    if (mode == Mode.DEMO && counts) Dim(
        "Follow along: do each rep at the same time as the 3D body (" +
            plan.segments.filter { it.kind != RepCoach.Kind.HOLD }.joinToString(", ") { "${it.kind.label.lowercase()} ${fmt1(Math.round((it.end - it.start) * 10) / 10.0)} s" } +
            "). It counts your $target reps."
    )
}

@Composable
private fun kindColor(k: RepCoach.Kind): Color {
    val p = LocalPalette.current
    return when (k) {
        RepCoach.Kind.LIFT -> p.accent
        RepCoach.Kind.LOWER -> p.accent2
        RepCoach.Kind.HOLD -> p.warn
        RepCoach.Kind.MOVE -> p.text
    }
}

@Composable
private fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(modifier.clip(RoundedCornerShape(50)).background(p.background.copy(alpha = .78f)).padding(horizontal = 12.dp, vertical = 5.dp)) {
        Text(text, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
    }
}
