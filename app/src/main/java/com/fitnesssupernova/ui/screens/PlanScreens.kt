package com.fitnesssupernova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.data.PLAN_REST
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.Planner
import com.fitnesssupernova.engine.RoutineVerdict
import com.fitnesssupernova.engine.Verdict
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.ui.NoticeKind
import com.fitnesssupernova.ui.notify
import com.fitnesssupernova.ui.undoable
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.components.BarChart
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.ConfirmDialog
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.Disclosure
import com.fitnesssupernova.ui.components.FoldList
import com.fitnesssupernova.ui.components.MoreLink
import com.fitnesssupernova.ui.components.PrimaryButton
import com.fitnesssupernova.ui.components.Screen
import com.fitnesssupernova.ui.components.SecondaryButton
import com.fitnesssupernova.ui.components.SectionTitle
import com.fitnesssupernova.ui.components.entrance
import com.fitnesssupernova.ui.components.pressable
import com.fitnesssupernova.ui.components.rememberHaptic

@Composable
private fun VerdictBadge(v: Verdict) {
    val p = LocalPalette.current
    val c = when (v) { Verdict.GO -> p.ok; Verdict.PARTIAL -> p.warn; Verdict.SKIP -> p.danger }
    Text(v.name, color = c, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 4.dp))
}

@Composable
private fun VerdictCard(v: RoutineVerdict, index: Int, highlight: Boolean, onStart: () -> Unit) {
    val p = LocalPalette.current
    CardBox(Modifier.fillMaxWidth().entrance(index), border = if (highlight) p.accent else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(v.routine.title, color = p.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            VerdictBadge(v.verdict)
        }
        FoldList(v.reasons, shown = 2) { Text("• $it", color = p.textDim, style = MaterialTheme.typography.bodySmall) }
        if (v.avoid.isNotEmpty()) {
            // the names first; why each one is better skipped only on request
            var why by remember { mutableStateOf(false) }
            Text("Better skip: " + v.avoid.take(4).joinToString(", ") { it.exercise.name } + if (v.avoid.size > 4) " and ${v.avoid.size - 4} more" else "", color = p.warn,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            MoreLink(if (why) "Hide why" else "Why", why, color = p.warn) { why = !why }
            if (why) v.avoid.forEach { Text("• ${it.exercise.name} — ${it.why}", color = p.warn.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall) }
        }
        PrimaryButton("Start", Modifier.fillMaxWidth(), enabled = v.routine.items.isNotEmpty(),
            color = if (v.verdict == Verdict.GO) p.accent else p.surfaceHigh, onClick = onStart)
    }
}

@Composable
fun TodayScreen() {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val start = rememberStarter()
    val day = Planner.todayIndex()
    val planned = d.weekPlan[day]
    val ranked = remember(d) { Planner.ranked(d) }
    Screen("Today · ${Planner.weekdays[day]}", onBack = { app.nav.pop() }) {
        SectionTitle("Weekly plan")
        when {
            planned == PLAN_REST -> CardBox(Modifier.fillMaxWidth(), border = p.accent2) {
                Text("Rest today", color = p.text, style = MaterialTheme.typography.titleMedium)
                Dim("Your weekly plan has a rest day. Muscles grow while they recover.")
            }
            planned != null && d.routine(planned) != null -> {
                val v = ranked.first { it.routine.id == planned }
                VerdictCard(v, 0, highlight = true) { start(v.routine.id) }
            }
            else -> CardBox(Modifier.fillMaxWidth()) {
                Text("Nothing planned", color = p.text, style = MaterialTheme.typography.titleMedium)
                Dim("Set up a week in Settings → Weekly routine, or pick from the ranking below.")
            }
        }
        SectionTitle("Ranked by need and recovery")
        if (ranked.isEmpty()) Dim("Create a routine in the Start tab first.")
        ranked.filter { it.routine.id != planned }.forEachIndexed { i, v -> VerdictCard(v, i + 1, highlight = false) { start(v.routine.id) } }
    }
}

@Composable
fun WeeklyPlanScreen() {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val haptic = rememberHaptic()
    var confirmClear by remember { mutableStateOf(false) }
    val plan = d.weekPlan
    val today = Planner.todayIndex()
    fun set(day: Int, v: String?) {
        app.repo.update { it.copy(weekPlan = it.weekPlan.toMutableList().also { l -> l[day] = v }) }
        val what = when (v) { null -> "nothing planned"; com.fitnesssupernova.data.PLAN_REST -> "rest day"; else -> d.routine(v)?.title ?: "routine" }
        app.notify("${Planner.weekdays[day]}: $what", NoticeKind.INFO)
    }
    Screen("Weekly routine", onBack = { app.nav.pop() }) {
        Planner.weekdays.forEachIndexed { day, name ->
            var menu by remember { mutableStateOf(false) }
            val id = plan[day]
            val label = when {
                id == null -> "Empty"
                id == PLAN_REST -> "Rest"
                else -> d.routine(id)?.title ?: "Empty"
            }
            val warnings = remember(d, day) { Planner.dayWarnings(d, plan, day) }
            CardBox(Modifier.fillMaxWidth().entrance(day), border = if (day == today) p.accent else if (warnings.isNotEmpty()) p.warn.copy(alpha = 0.6f) else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name + if (day == today) " (today)" else "", color = p.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Box {
                        Text(label, color = when { id == null -> p.textDim; id == PLAN_REST -> p.accent2; else -> p.text },
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(p.surfaceHigh).pressable { menu = true }
                                .padding(horizontal = 12.dp, vertical = 8.dp))
                        DropdownMenu(menu, { menu = false }, containerColor = p.surfaceHigh) {
                            DropdownMenuItem(text = { Text("Empty") }, onClick = { menu = false; set(day, null) })
                            DropdownMenuItem(text = { Text("Rest") }, onClick = { menu = false; set(day, PLAN_REST) })
                            d.routines.forEach { r -> DropdownMenuItem(text = { Text(r.title) }, onClick = { menu = false; set(day, r.id) }) }
                        }
                    }
                }
                FoldList(warnings, shown = 1, color = p.warn) { Text("⚠ $it", color = p.warn, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Fill empty days", Modifier.weight(1f), enabled = plan.any { it == null } && d.routines.isNotEmpty()) {
                haptic(true)
                val empty = plan.count { it == null }
                app.undoable("Filled $empty empty day${if (empty == 1) "" else "s"} around your recovery", NoticeKind.SUCCESS) {
                    app.repo.update { it.copy(weekPlan = Planner.fillEmpty(it, it.weekPlan)) }
                }
            }
            SecondaryButton("Clear", Modifier.weight(1f)) { confirmClear = true }
        }
        SectionTitle("Weekly sets per muscle group")
        CardBox(Modifier.fillMaxWidth()) {
            val groups = remember(d) { Engine.groupSets(Planner.planSets(d, plan)) }
            BarChart(groups.map { it.key.label to it.value }, bandLow = Engine.IDEAL_SETS_LOW.toDouble(), bandHigh = Engine.IDEAL_SETS_HIGH.toDouble()) { v ->
                when {
                    v <= 0 -> p.level(com.fitnesssupernova.engine.Level.GREY)
                    v < Engine.IDEAL_SETS_LOW -> p.warn
                    v <= Engine.IDEAL_SETS_HIGH -> p.accent2
                    else -> p.accent
                }
            }
            Dim("Shaded: the 10–20 effective sets per week target. A group counts its most-trained muscle; a set counts 1 for the main muscles (share at least 35 % of the exercise's biggest share) and 0.5 for helpers (15–35 %).")
        }
        CardBox(Modifier.fillMaxWidth(), border = p.accent2.copy(alpha = 0.5f)) { Disclosure("How the app decides") {
            Guide("Volume", "10–20 hard sets per muscle per week. More weekly sets give more growth up to roughly this range (Schoenfeld et al. 2017, dose–response meta-analysis).")
            Guide("Counting sets", "Direct sets count fully, indirect sets count half — fractional counting fits the growth data best (Pelland et al. 2024).")
            Guide("Recovery", "At least 48 h before loading a muscle hard again; 72 h after more than ~7 sets and 96 h after more than ~12 in a session. Train each muscle at least twice a week (ACSM guidelines).")
            Guide("Strain band", "Each session's strain should land at 100–120 % of the muscle's ideal (confirmed by reaching failure). Above that is an overload: 7 days of rest, then a lowered band that recovers over 21 days.")
            Guide("Filling days", "\"Fill empty days\" picks the routine that best closes weekly volume gaps without training the same muscles on consecutive days or going over 20 sets, and keeps at least one rest day.")
            Guide("Injuries", "Injured muscles cap loads (mild 90 %, moderate 70 %, severe 50 %), lengthen rest timers and push exercises to the \"Better skip\" list.")
        } }
    }
    if (confirmClear) ConfirmDialog("Clear the weekly plan?", "All 7 days become empty.", confirm = "Clear",
        onConfirm = { confirmClear = false; app.undoable("Weekly plan cleared") { app.repo.update { it.copy(weekPlan = List(7) { null }) } } }, onDismiss = { confirmClear = false })
}

@Composable
private fun Guide(title: String, text: String) {
    val p = LocalPalette.current
    Column(Modifier.padding(top = 4.dp)) {
        Text(title, color = p.accent2, style = MaterialTheme.typography.labelLarge)
        Text(text, color = p.textDim, style = MaterialTheme.typography.bodySmall)
    }
}
