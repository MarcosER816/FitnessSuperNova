package com.fitnesssupernova.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.data.DoneSet
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.fmt1
import com.fitnesssupernova.engine.fmtW
import com.fitnesssupernova.gl.Body3D
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.ui.NoticeKind
import com.fitnesssupernova.ui.notify
import com.fitnesssupernova.ui.undoable
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.Route
import com.fitnesssupernova.ui.Tab
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.ConfirmDialog
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.Dot
import com.fitnesssupernova.ui.components.PrimaryButton
import com.fitnesssupernova.ui.components.Screen
import com.fitnesssupernova.ui.components.SecondaryButton
import com.fitnesssupernova.ui.components.SectionTitle
import com.fitnesssupernova.ui.components.entrance
import com.fitnesssupernova.ui.components.rememberHaptic
import kotlin.math.roundToInt

private fun delta(v: Double, unit: String = ""): String {
    if (Math.abs(v) < 1e-9) return "±0$unit"
    return (if (v > 0) "+" else "−") + fmt1(Math.round(Math.abs(v) * 10) / 10.0) + unit
}

@Composable
fun SummaryScreen(route: Route.Summary) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val haptic = rememberHaptic()
    val draft = route.draft
    val strained = remember(route.key) {
        Engine.sessionStrain(d, draft.entries).first.entries.sortedByDescending { it.value }
            .filter { e -> draft.entries.any { en -> d.exercise(en.exerciseId)?.let { e.key in com.fitnesssupernova.engine.Engine.involvedMuscles(it) } == true } }
            .map { it.key }
    }
    var discard by remember { mutableStateOf(false) }

    fun finish() {
        app.nav.popTo { it is Route.Home }
        app.nav.switchTab(Tab.PROGRESS)
    }

    BackHandler {
        when (route.step) {
            0 -> discard = true
            1 -> if (route.failureIndex > 0) route.failureIndex-- else route.step = 0
            else -> finish()
        }
    }

    when (route.step) {
        0 -> Screen("Session summary") {
            val mins = ((draft.end - draft.start) / 60000).toInt()
            Dim("${draft.routineTitle} · $mins min · ${draft.entries.size} exercises")
            draft.entries.forEachIndexed { i, e ->
                val ex = d.exercise(e.exerciseId) ?: return@forEachIndexed
                CardBox(Modifier.fillMaxWidth().entrance(i)) {
                    Text(ex.name, color = p.text, style = MaterialTheme.typography.titleMedium)
                    if (ex.type == ExType.CARDIO) {
                        ResultRow("Time", "${fmt1(Math.round(e.minutes * 10) / 10.0)} min", delta(e.minutes - e.planned.minutes, " min"))
                        ResultRow("Intensity", fmt1(e.intensity), delta(e.intensity - e.planned.intensity))
                        if (e.kmh != null) ResultRow("Speed", "${fmt1(e.kmh)} km/h", delta(e.kmh - (e.planned.kmh ?: e.kmh), " km/h"))
                    } else {
                        var counter = HashMap<String?, Int>()
                        e.sets.forEach { s: DoneSet ->
                            val n = counter.getOrDefault(s.side, 0)
                            counter[s.side] = n + 1
                            val plan = e.planned.sets.getOrNull(n) ?: e.planned.sets.lastOrNull()
                            val label = "Set ${n + 1}" + (s.side?.let { " ($it)" } ?: "")
                            val dl = if (plan == null) "extra" else "${delta((s.reps - plan.reps).toDouble(), " reps")}, ${delta(s.weight - plan.weight, " kg")}"
                            ResultRow(label, "${s.reps} × ${fmtW(s.weight)}", if (n >= e.planned.sets.size) "extra set" else dl)
                        }
                        counter = HashMap()
                    }
                }
            }
            PrimaryButton(if (strained.isEmpty()) "Save session" else "Next: failure check", Modifier.fillMaxWidth()) {
                haptic(false)
                route.step = if (strained.isEmpty()) 2 else 1
            }
        }
        1 -> {
            val m = strained.getOrNull(route.failureIndex)
            if (m == null) { LaunchedEffect(Unit) { route.step = 2 }; return }
            Screen("Failure check", scroll = true) {
                Dim("Muscle ${route.failureIndex + 1} of ${strained.size}")
                Box(Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(20.dp))) {
                    Body3D(
                        props = bodyProps(p, d).copy(blink = m, focusGroup = MuscleCatalog.get(m)?.group, deep = MuscleCatalog.get(m)?.deep == true),
                        modifier = Modifier.fillMaxWidth().height(330.dp),
                    )
                }
                Text(MuscleCatalog.name(m), color = p.text, style = MaterialTheme.typography.titleLarge)
                Text("Did you reach failure in this muscle?", color = p.text, style = MaterialTheme.typography.titleMedium)
                val rec = d.muscles[m]
                Dim(
                    "Failure: you could not have done one more rep with good form. " +
                        if (rec?.confirmed == true) "\"Yes\" fine-tunes how much work this muscle needs."
                        else "\"Yes\" tells the app how much work this muscle needs, so its targets fit you."
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("No", Modifier.weight(1f)) {
                        haptic(false); route.yes[m] = false; next(route, strained.size)
                    }
                    PrimaryButton("Yes", Modifier.weight(1f)) {
                        haptic(true); route.yes[m] = true; next(route, strained.size)
                    }
                }
                SecondaryButton("Skip the rest", Modifier.fillMaxWidth()) { route.step = 2 }
            }
        }
        else -> {
            LaunchedEffect(Unit) {
                if (route.committed == null) {
                    app.repo.update { data ->
                        val res = Engine.commit(data, draft, route.yes.filterValues { it }.keys)
                        route.committed = res
                        res.data
                    }
                }
            }
            val res = route.committed
            Screen("Session saved") {
                if (res == null) { Dim("Saving…"); return@Screen }
                if (res.alerts.isNotEmpty()) {
                    SectionTitle("Heads up")
                    res.alerts.forEachIndexed { i, a ->
                        CardBox(Modifier.fillMaxWidth().entrance(i), border = if (a.severe) p.accent else p.warn.copy(alpha = 0.6f)) {
                            Text(a.text, color = p.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else CardBox(Modifier.fillMaxWidth(), border = p.ok) { Text("All muscles within safe limits. Nice work!", color = p.text) }
                SectionTitle("Strain by muscle")
                val st = remember(res) { statuses(res.data) }
                res.session.load.entries.sortedByDescending { it.value }.forEachIndexed { i, (m, ratio) ->
                    Row(Modifier.fillMaxWidth().entrance(i + 2), verticalAlignment = Alignment.CenterVertically) {
                        Dot(st[m]?.let { p.level(it.level) } ?: Color.Gray, 12.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(MuscleCatalog.name(m), color = p.text, modifier = Modifier.weight(1f))
                        Text("${(ratio * 100).roundToInt()} %", color = p.text, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Dim("${fmt1(Math.round((res.session.effSets[m] ?: 0.0) * 10) / 10.0)} sets", Modifier.width(56.dp))
                    }
                }
                PrimaryButton("Done", Modifier.fillMaxWidth()) {
                    haptic(true)
                    val sets = res.session.entries.sumOf { it.sets.size }
                    val mins = ((res.session.end - res.session.start) / 60000).toInt()
                    app.notify("Session saved: $sets sets in $mins min · ${res.session.load.size} muscles trained", if (res.alerts.any { it.severe }) NoticeKind.WARN else NoticeKind.SUCCESS)
                    finish()
                }
            }
        }
    }
    if (discard) ConfirmDialog(
        "Discard this session?", "Nothing from this workout will be saved.", confirm = "Discard",
        onConfirm = { discard = false; finish() }, onDismiss = { discard = false },
    )
}

private fun next(route: Route.Summary, total: Int) {
    if (route.failureIndex + 1 >= total) route.step = 2 else route.failureIndex++
}

@Composable
private fun ResultRow(label: String, value: String, delta: String) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = p.textDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(76.dp))
        Text(value, color = p.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(delta, color = when {
            delta.startsWith("+") -> p.ok
            delta.startsWith("−") -> p.warn
            else -> p.textDim
        }, style = MaterialTheme.typography.bodySmall)
    }
}
