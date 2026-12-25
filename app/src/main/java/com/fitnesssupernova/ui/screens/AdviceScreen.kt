package com.fitnesssupernova.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Routine
import com.fitnesssupernova.engine.Advice
import com.fitnesssupernova.engine.fmt1
import com.fitnesssupernova.engine.fmtW
import com.fitnesssupernova.ui.AppState
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.ui.NoticeKind
import com.fitnesssupernova.ui.notify
import com.fitnesssupernova.ui.undoable
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.Route
import com.fitnesssupernova.ui.Workout
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.FoldList
import com.fitnesssupernova.ui.components.PrimaryButton
import com.fitnesssupernova.ui.components.Screen
import com.fitnesssupernova.ui.components.SecondaryButton
import com.fitnesssupernova.ui.components.entrance
import com.fitnesssupernova.ui.components.rememberHaptic
import kotlin.math.roundToInt

fun startWorkout(app: AppState, r: Routine) {
    app.workout = Workout(r, app.repo.value)
    app.nav.replace(Route.Play())
}

@Composable
fun AdviceScreen(route: Route.Advice) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val haptic = rememberHaptic()
    val r = d.routine(route.routineId)
    if (r == null) { Screen("Load advice", onBack = { app.nav.pop() }) { Dim("This routine was deleted.") }; return }
    val advice = remember(route.key) { Advice.advise(d, r) }
    Screen(if (route.startAfter) "Before you start" else "Adapt: ${r.title}", onBack = { app.nav.pop() }) {
        Dim("What to lift in each set, from your last session: hit all your reps → more weight; close → same again; far off → a little less. Changes are in blue.")
        if (advice.isEmpty()) Dim("This routine has no exercises yet.")
        advice.forEachIndexed { i, a ->
            CardBox(Modifier.fillMaxWidth().entrance(i), border = if (a.factor < 1) p.warn.copy(alpha = 0.6f) else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(a.exercise.name, color = p.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (a.factor < 1) Text("max ${(a.factor * 100).roundToInt()} % load", color = p.warn, style = MaterialTheme.typography.labelMedium)
                }
                Dim(a.reason)
                if (a.exercise.type == ExType.CARDIO) {
                    Text(
                        "${fmt1(a.item.minutes)} min → ${fmt1(a.minutes)} min · intensity ${fmt1(a.item.intensity)} → ${fmt1(a.intensity)}" +
                            (a.kmh?.let { " · ${fmt1(a.item.kmh ?: it)} → ${fmt1(it)} km/h" } ?: ""),
                        color = p.text, style = MaterialTheme.typography.bodyMedium,
                    )
                } else a.sets.forEach { s ->
                    val changed = s.reps != s.planReps || s.weight != s.planWeight
                    Column(Modifier.padding(vertical = 2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Set ${s.index + 1}", color = p.textDim, modifier = Modifier.width(50.dp), style = MaterialTheme.typography.bodySmall)
                            Text("${s.planReps} × ${fmtW(s.planWeight)}", color = p.textDim, style = MaterialTheme.typography.bodyMedium)
                            Text("  →  ", color = p.textDim)
                            Text("${s.reps} × ${fmtW(s.weight)}", color = if (changed) p.accent2 else p.text, fontWeight = FontWeight.Bold)
                        }
                        if (s.index > 0 && s.reason != a.sets[0].reason) Dim(s.reason, Modifier.padding(start = 50.dp))
                    }
                }
                FoldList(a.notes, shown = 1, color = p.warn) { Text("• $it", color = p.warn, style = MaterialTheme.typography.bodySmall) }
            }
        }
        val anyChange = advice.any { it.changed }
        if (route.startAfter) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Ignore and start", Modifier.weight(1f)) { haptic(true); startWorkout(app, r) }
                PrimaryButton("Apply and start", Modifier.weight(1f), enabled = advice.isNotEmpty()) {
                    haptic(true)
                    val nr = Advice.apply(r, advice)
                    if (anyChange) app.repo.upsertRoutine(nr)
                    val n = advice.count { it.changed }
                    app.notify(if (anyChange) "Applied advice to $n exercise${if (n == 1) "" else "s"}: good luck!" else "Plan unchanged: good luck!")
                    startWorkout(app, nr)
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Ignore", Modifier.weight(1f)) { app.nav.pop() }
                PrimaryButton("Apply to routine", Modifier.weight(1f), enabled = anyChange) {
                    haptic(true)
                    val n = advice.count { it.changed }
                    app.undoable("Updated $n exercise${if (n == 1) "" else "s"} in \"${r.title}\"", NoticeKind.SUCCESS) { app.repo.upsertRoutine(Advice.apply(r, advice)) }
                    app.nav.pop()
                }
            }
        }
    }
}
