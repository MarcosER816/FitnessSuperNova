package com.fitnesssupernova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.MuscleGroup
import com.fitnesssupernova.data.PLAN_REST
import com.fitnesssupernova.data.Severity
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.Planner
import com.fitnesssupernova.engine.Verdict
import com.fitnesssupernova.engine.fmt1
import com.fitnesssupernova.gl.Body3D
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.Route
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.Dot
import com.fitnesssupernova.ui.components.LineChart
import com.fitnesssupernova.ui.components.Screen
import com.fitnesssupernova.ui.components.SectionTitle
import com.fitnesssupernova.ui.components.Series
import com.fitnesssupernova.ui.components.StatBox
import com.fitnesssupernova.ui.components.entrance
import com.fitnesssupernova.ui.components.pressable
import com.fitnesssupernova.util.fmtDate
import kotlin.math.roundToInt

@Composable
fun TodayBanner(d: AppData) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val day = Planner.todayIndex()
    val planned = d.weekPlan[day]
    val suggestion = remember(d, day) {
        when {
            planned == PLAN_REST -> "Rest day — recovery is training too"
            planned != null && d.routine(planned) != null -> {
                val v = Planner.evaluate(d, d.routine(planned)!!)
                "${d.routine(planned)!!.title} · ${v.verdict.name}"
            }
            else -> Planner.ranked(d).firstOrNull { it.verdict != Verdict.SKIP }?.let { "Suggested: ${it.routine.title}" } ?: "Nothing planned — tap for advice"
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(p.accent.copy(alpha = 0.45f), p.accent2.copy(alpha = 0.3f))))
            .pressable { app.nav.push(Route.Today()) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.WbSunny, null, tint = p.text)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Today · ${Planner.weekdays[day]}", color = p.text, style = MaterialTheme.typography.titleMedium)
            Text(suggestion, color = p.text.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.Filled.ChevronRight, null, tint = p.text)
    }
}

@Composable
fun ProgressHome() {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val st = remember(d) { statuses(d) }
    var focusName by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = focusName?.let { MuscleGroup.valueOf(it) }
    var deep by rememberSaveable { mutableStateOf(false) }
    var layer by rememberSaveable { mutableStateOf(com.fitnesssupernova.gl.LAYER_MUSCLE) }
    var effort by rememberSaveable { mutableStateOf(false) }
    Screen("Progress") {
        TodayBanner(d)
        Box(Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(20.dp))) {
            Body3D(
                props = bodyProps(p, d).copy(colors = levelColors(p, st), focusGroup = focus, deep = deep, layer = layer, effort = effort),
                modifier = Modifier.fillMaxWidth().height(420.dp),
                pickFilter = { focus == null || it.group == focus },
            ) { id ->
                val m = id?.let { MuscleCatalog.get(it) } ?: return@Body3D
                if (focus == null) focusName = m.group.name
                else app.nav.push(Route.MuscleDetail(m.id))
            }
            if (layer == com.fitnesssupernova.gl.LAYER_MUSCLE) DeepToggle(deep, Modifier.align(Alignment.TopEnd).padding(10.dp)) { deep = it }
            BodyLayers(layer, effort, Modifier.align(Alignment.BottomStart).padding(10.dp), { layer = it }) { effort = it }
            if (focus != null) {
                Row(
                    Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(50))
                        .background(p.surfaceHigh).pressable { focusName = null }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = p.text, modifier = Modifier.padding(end = 6.dp))
                    Text("To whole body", color = p.text, style = MaterialTheme.typography.labelLarge)
                }
            }
            Dim(
                if (focus == null) "Drag to rotate · pinch to zoom · tap a muscle group" else "${focus.label}: tap a muscle for details",
                Modifier.align(Alignment.BottomCenter).padding(start = 10.dp, end = 10.dp, bottom = 52.dp),
            )
        }
        Legend()
        val groups = if (focus != null) listOf(focus) else MuscleGroup.entries
        groups.forEachIndexed { gi, g ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).pressable { focusName = if (focus == g) null else g.name }.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle(g.label, Modifier.weight(1f))
                Dim(if (focus == g) "show all" else "zoom", color = p.accent2)
            }
            CardBox(Modifier.fillMaxWidth().entrance(gi), padding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)) {
                MuscleCatalog.inGroup(g).forEach { m ->
                    val s = st.getValue(m.id)
                    Row(
                        Modifier.fillMaxWidth().pressable { app.nav.push(Route.MuscleDetail(m.id)) }.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Dot(p.level(s.level), 12.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.name + if (m.deep) " (deep)" else "", color = p.text, style = MaterialTheme.typography.bodyMedium)
                            Dim(s.reason)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (s.ratio > 0) Text("${(s.ratio * 100).roundToInt()} %", color = p.text, style = MaterialTheme.typography.labelLarge)
                            Dim("${fmt1(Math.round(s.weeklySets * 10) / 10.0)} sets/wk")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MuscleDetailScreen(muscleId: String) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val m = MuscleCatalog.get(muscleId) ?: return
    val s = remember(d) { Engine.status(d, muscleId) }
    val rec = d.muscles[muscleId]
    var range by rememberSaveable { mutableStateOf(Range.MONTH) }
    var deep by rememberSaveable { mutableStateOf(m.deep) }
    val now = System.currentTimeMillis()
    Screen(m.name, onBack = { app.nav.pop() }, backLabel = "To muscle list") {
        Dim(m.group.label + if (m.subNames.isNotEmpty()) " · " + m.subNames.joinToString() else "")
        Box(Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(20.dp))) {
            Body3D(
                props = bodyProps(p, d).copy(colors = mapOf(muscleId to p.levelArgb(s.level).toInt()), focusGroup = m.group, selected = muscleId, dimOthers = true, deep = deep),
                modifier = Modifier.fillMaxWidth().height(240.dp),
            )
            DeepToggle(deep, Modifier.align(Alignment.TopEnd).padding(10.dp)) { deep = it }
        }
        CardBox(Modifier.fillMaxWidth().entrance(0), border = p.level(s.level).copy(alpha = 0.7f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(p.level(s.level), 14.dp)
                Spacer(Modifier.width(10.dp))
                Text(s.level.label, color = p.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (s.ratio > 0) Text("${(s.ratio * 100).roundToInt()} % of ideal", color = p.text, fontWeight = FontWeight.Bold)
            }
            Dim(s.reason)
            Dim("Target band: ${(s.band.low * 100).roundToInt()}–${(s.band.high * 100).roundToInt()} % of the ideal strain" +
                if (rec?.confirmed == true) " (ideal confirmed by failure)" else if (rec != null) " (ideal estimated — confirm failure after a session)" else "")
        }
        if (s.warning) CardBox(Modifier.fillMaxWidth(), border = p.warn) {
            Text("⚠ Strain is high", color = p.warn, fontWeight = FontWeight.Bold)
            Dim("Last session was near the top of the band. Keep the next one lighter or hold the load.")
        }
        if (s.injury != Severity.OK) CardBox(Modifier.fillMaxWidth(), border = p.accent) {
            Text("Injury: ${s.injury.label}", color = p.accent, fontWeight = FontWeight.Bold)
            Dim("Loads for exercises using this muscle are capped at ${(s.injury.factor * 100).roundToInt()} %, rest timers are longer, and moderate/severe injuries put those exercises on the \"Better skip\" list.")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val ws = s.weeklySets
            StatBox("Weekly sets", fmt1(Math.round(ws * 10) / 10.0), Modifier.weight(1f), sub = "Ideal ${Engine.IDEAL_SETS_LOW}–${Engine.IDEAL_SETS_HIGH}",
                color = when { ws < Engine.IDEAL_SETS_LOW -> p.warn; ws > Engine.IDEAL_SETS_HIGH -> p.accent; else -> p.accent2 })
            val until = maxOf(s.overloadRestUntil, s.recoveringUntil)
            StatBox("Rest until", if (until > now) fmtDate(until) else "Ready", Modifier.weight(1f),
                sub = if (s.overloadRestUntil > now) "Overload rest" else if (until > now) "Recovering" else s.lastTrained.takeIf { it > 0 }?.let { "Last: ${fmtDate(it)}" })
        }
        RangeChips(range) { range = it }
        val from = now - range.days * com.fitnesssupernova.engine.DAY
        val sessions = d.sessions.filter { it.end >= from && (it.strain[muscleId] ?: 0.0) > 0 }
        SectionTitle("Strain vs ideal (%)")
        CardBox(Modifier.fillMaxWidth()) {
            LineChart(listOf(Series("Strain", sessions.map { it.end to (it.load[muscleId] ?: 0.0) * 100 }, p.graph1)),
                unit = "%", bandLow = s.band.low * 100, bandHigh = s.band.high * 100, xMin = from, xMax = now)
        }
        SectionTitle("Effective sets per week")
        CardBox(Modifier.fillMaxWidth()) {
            LineChart(listOf(Series("Sets", weekly(d, range, now) { ss -> ss.sumOf { it.effSets[muscleId] ?: 0.0 } }, p.graph2)),
                bandLow = Engine.IDEAL_SETS_LOW.toDouble(), bandHigh = Engine.IDEAL_SETS_HIGH.toDouble(), xMin = from, xMax = now)
        }
        SectionTitle("Max weight lifted by this muscle")
        CardBox(Modifier.fillMaxWidth()) {
            val pts = sessions.mapNotNull { ss ->
                ss.entries.filter { en -> d.exercise(en.exerciseId)?.let { muscleId in Engine.involvedMuscles(it) } == true }
                    .flatMap { it.sets }.maxOfOrNull { it.weight }?.takeIf { it > 0 }?.let { ss.end to it }
            }
            LineChart(listOf(Series("kg", pts, p.graph1)), unit = "", xMin = from, xMax = now)
        }
        if (m.action.isNotEmpty() || m.attachments.isNotEmpty() || m.training.isNotEmpty()) {
            SectionTitle("Anatomy")
            CardBox(Modifier.fillMaxWidth()) {
                if (m.action.isNotEmpty()) { Text("What it does", color = p.textDim, style = MaterialTheme.typography.labelMedium); Text(m.action, color = p.text) }
                if (m.attachments.isNotEmpty()) { Text("Attachments", color = p.textDim, style = MaterialTheme.typography.labelMedium); Text(m.attachments, color = p.text) }
                if (m.training.isNotEmpty()) { Text("Train it with", color = p.textDim, style = MaterialTheme.typography.labelMedium); Text(m.training, color = p.text) }
                if (m.deep) Dim("Deep muscle: switch on \"Deep layer\" to see it.")
            }
        }
        SectionTitle("Exercises that target it")
        val exs = d.exercises.filter { (it.strain[muscleId] ?: 0) > 0 }.sortedByDescending { it.strain[muscleId] }
        if (exs.isEmpty()) Dim("No exercise targets this muscle yet.")
        exs.forEachIndexed { i, ex ->
            CardBox(Modifier.fillMaxWidth().entrance(i), onClick = { app.nav.push(Route.ExerciseDetail(ex.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ex.name, color = p.text, modifier = Modifier.weight(1f))
                    Text("${ex.strain[muscleId]} %", color = p.accent2, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
