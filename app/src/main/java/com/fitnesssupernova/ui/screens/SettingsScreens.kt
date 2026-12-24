@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fitnesssupernova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.data.Gear
import com.fitnesssupernova.data.AppColors
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.Severity
import com.fitnesssupernova.data.Stat
import com.fitnesssupernova.engine.fmt1
import com.fitnesssupernova.gl.BodyColors
import com.fitnesssupernova.gl.Body3D
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.ui.NoticeKind
import com.fitnesssupernova.ui.notify
import com.fitnesssupernova.ui.undoable
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.Route
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.Chip
import com.fitnesssupernova.ui.components.ConfirmDialog
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.Field
import com.fitnesssupernova.ui.components.LineChart
import com.fitnesssupernova.ui.components.PrimaryButton
import com.fitnesssupernova.ui.components.Screen
import com.fitnesssupernova.ui.components.SecondaryButton
import com.fitnesssupernova.ui.components.SectionTitle
import com.fitnesssupernova.ui.components.Series
import com.fitnesssupernova.ui.components.entrance
import com.fitnesssupernova.ui.components.pressable
import com.fitnesssupernova.ui.components.rememberHaptic
import com.fitnesssupernova.util.toast
import java.util.Calendar

private data class ColorSlot(val label: String, val get: (AppColors) -> Long, val set: (AppColors, Long) -> AppColors)

private val colorSlots = listOf(
    ColorSlot("Background", { it.background }, { c, v -> c.copy(background = v) }),
    ColorSlot("Grey · no data", { it.grey }, { c, v -> c.copy(grey = v) }),
    ColorSlot("Red · under-trained", { it.red }, { c, v -> c.copy(red = v) }),
    ColorSlot("Yellow · low", { it.yellow }, { c, v -> c.copy(yellow = v) }),
    ColorSlot("Green · good", { it.green }, { c, v -> c.copy(green = v) }),
    ColorSlot("Blue · ideal band", { it.blue }, { c, v -> c.copy(blue = v) }),
    ColorSlot("Purple · too much / injured", { it.purple }, { c, v -> c.copy(purple = v) }),
    ColorSlot("Graph colour 1", { it.graph1 }, { c, v -> c.copy(graph1 = v) }),
    ColorSlot("Graph colour 2", { it.graph2 }, { c, v -> c.copy(graph2 = v) }),
)

@Composable
fun SettingsHome() {
    val app = LocalApp.current
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val d = appData()
    val prefs = d.prefs
    val haptic = rememberHaptic()
    var editing by remember { mutableStateOf<ColorSlot?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    val latest = d.stats.maxByOrNull { it.date }
    var weight by rememberSaveable { mutableStateOf(latest?.weight?.let { fmt1(it) } ?: "") }
    var height by rememberSaveable { mutableStateOf(latest?.height?.let { fmt1(it) } ?: "") }

    Screen("Settings") {
        SectionTitle("Training")
        CardBox(Modifier.fillMaxWidth().entrance(0)) {
            Text("Dominant hand", color = p.text, style = MaterialTheme.typography.titleMedium)
            Dim("Unilateral exercises start with the non-dominant side.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Right", selected = prefs.dominantRight) { app.repo.setPrefs(prefs.copy(dominantRight = true)); app.notify("Right-handed: one-sided sets start with the left side", NoticeKind.INFO) }
                Chip("Left", selected = !prefs.dominantRight) { app.repo.setPrefs(prefs.copy(dominantRight = false)); app.notify("Left-handed: one-sided sets start with the right side", NoticeKind.INFO) }
            }
        }
        CardBox(Modifier.fillMaxWidth().entrance(1)) {
            Text("Weight steps", color = p.text, style = MaterialTheme.typography.titleMedium)
            Dim("How much the ▲▼ steppers add or take away, and how load advice is rounded. Each exercise uses the step of " +
                "its equipment; a piece in My equipment can have its own.")
            Gear.kinds.filter { it.step != null }.forEach { k ->
                val cur = prefs.gearSteps[k.id] ?: k.step!!
                Text(k.label, color = p.text, fontWeight = FontWeight.Bold)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Gear.stepChoices.forEach { s ->
                        Chip("${fmt1(s)} kg", selected = cur == s) {
                            app.repo.setPrefs(prefs.copy(gearSteps = if (s == k.step) prefs.gearSteps - k.id else prefs.gearSteps + (k.id to s)))
                            app.notify("${k.label}: weights now change by ${fmt1(s)} kg", NoticeKind.INFO)
                        }
                    }
                }
            }
            Text("Body weight and others", color = p.text, fontWeight = FontWeight.Bold)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Gear.stepChoices.forEach { s ->
                    Chip("${fmt1(s)} kg", selected = prefs.weightStep == s) { app.repo.setPrefs(prefs.copy(weightStep = s)); app.notify("Exercises without weight equipment now change by ${fmt1(s)} kg", NoticeKind.INFO) }
                }
            }
        }
        CardBox(Modifier.fillMaxWidth().entrance(2)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Rest timer", color = p.text, style = MaterialTheme.typography.titleMedium)
                    Dim("Recommended rest between sets, exercises and sides.")
                }
                Switch(prefs.restTimer, { haptic(false); app.repo.setPrefs(prefs.copy(restTimer = it)); app.notify(if (it) "Rest timer on: a countdown after each set" else "Rest timer off: the next set starts right away", NoticeKind.INFO) },
                    colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
            }
        }
        CardBox(Modifier.fillMaxWidth().entrance(2)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Strain from movements", color = p.text, style = MaterialTheme.typography.titleMedium)
                    Dim("Exercises with a 3D movement work out each muscle's strain from the weight, how far it moves and which muscles shorten or lengthen. Off: reps × weight × the exercise's shares.")
                }
                Switch(prefs.movementStrain, { haptic(false); app.repo.setPrefs(prefs.copy(movementStrain = it)); app.notify(if (it) "Strain now comes from each exercise's movement" else "Strain now uses reps × weight × the exercise's shares", NoticeKind.INFO) },
                    colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
            }
        }
        CardBox(Modifier.fillMaxWidth().entrance(2)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Anatomy colours", color = p.text, style = MaterialTheme.typography.titleMedium)
                    Dim("Every muscle on the 3D body in its own colour, like an anatomy atlas. Off: muscles show their status colours (each a slightly different shade of it).")
                }
                Switch(prefs.anatomyColors, { haptic(false); app.repo.setPrefs(prefs.copy(anatomyColors = it)); app.notify(if (it) "Each muscle now has its own colour" else "Muscles show their status colours again", NoticeKind.INFO) },
                    colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
            }
        }
        CardBox(Modifier.fillMaxWidth().entrance(2)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Native 3D engine (beta)", color = p.text, style = MaterialTheme.typography.titleMedium)
                    Dim("Draws the 3D body with the app's own OpenGL renderer instead of the web page. Still being built: for now it shows the standard body standing, with colours, layers, the deep view and taps.")
                }
                Switch(prefs.nativeAvatar, { haptic(false); app.repo.setPrefs(prefs.copy(nativeAvatar = it)); app.notify(if (it) "3D body now drawn natively (beta)" else "3D body drawn by the web page again", NoticeKind.INFO) },
                    colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
            }
        }
        NavRow(Icons.Filled.Person, "My avatar", if (prefs.avatar == null) "Shape the 3D body: sex, height, proportions, muscle, fat and skin" else "Your own body, shown in every 3D view", 3) { app.nav.push(Route.Avatar()) }
        NavRow(Icons.Filled.CalendarMonth, "Weekly routine", "Plan each day and check recovery conflicts", 3) { app.nav.push(Route.WeeklyPlan()) }
        NavRow(Icons.Filled.Healing, "Injuries", "Mark injured muscles on the body", 4) { app.nav.push(Route.Injuries()) }
        NavRow(Icons.Filled.FitnessCenter, "My equipment",
            if (d.equipment.isEmpty()) "Set up your bars, benches, dumbbells and cables" else "${d.equipment.size} piece${if (d.equipment.size == 1) "" else "s"} set up", 5) {
            app.nav.push(Route.EquipmentList())
        }

        SectionTitle("Colours")
        CardBox(Modifier.fillMaxWidth().entrance(5), padding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)) {
            colorSlots.forEach { slot ->
                Row(Modifier.fillMaxWidth().pressable { editing = slot }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(Color(slot.get(prefs.colors))).border(1.dp, p.outline, RoundedCornerShape(8.dp)))
                    Spacer(Modifier.width(12.dp))
                    Text(slot.label, color = p.text, modifier = Modifier.weight(1f))
                    Dim(hex(slot.get(prefs.colors)))
                }
            }
        }
        SecondaryButton("Restore default colors", Modifier.fillMaxWidth()) { confirmReset = true }

        SectionTitle("Personal stats")
        CardBox(Modifier.fillMaxWidth()) {
            Dim("Body weight is used for bodyweight exercises (60 % of body mass counts as load).")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Weight (kg)", weight, { weight = it }, Modifier.weight(1f), keyboard = KeyboardType.Decimal)
                Field("Height (cm)", height, { height = it }, Modifier.weight(1f), keyboard = KeyboardType.Decimal)
            }
            PrimaryButton("Save today's stats", Modifier.fillMaxWidth()) {
                val w = weight.replace(',', '.').toDoubleOrNull()
                val h = height.replace(',', '.').toDoubleOrNull()
                if (w == null || w !in 20.0..400.0 || h == null || h !in 80.0..260.0) {
                    app.notify("Enter a weight (20–400 kg) and height (80–260 cm)", NoticeKind.WARN); return@PrimaryButton
                }
                val today = startOfDay(System.currentTimeMillis())
                val prev = d.stats.filter { startOfDay(it.date) != today }.maxByOrNull { it.date }
                app.repo.update { dd -> dd.copy(stats = dd.stats.filter { startOfDay(it.date) != today } + Stat(System.currentTimeMillis(), w, h)) }
                haptic(true)
                val change = prev?.let { pv ->
                    val dw = w - pv.weight
                    if (kotlin.math.abs(dw) < .05) " · same weight as on ${com.fitnesssupernova.util.fmtDate(pv.date)}"
                    else " · ${if (dw > 0) "+" else "−"}${fmt1(kotlin.math.abs(dw))} kg since ${com.fitnesssupernova.util.fmtDate(pv.date)}"
                } ?: ""
                app.notify("Saved: ${fmt1(w)} kg, ${fmt1(h)} cm$change")
            }
        }
        SectionTitle("Weight over time (kg)")
        CardBox(Modifier.fillMaxWidth()) { LineChart(listOf(Series("kg", d.stats.map { it.date to it.weight }, p.graph1)), emptyText = "Save your stats to see the chart") }
        SectionTitle("Height over time (cm)")
        CardBox(Modifier.fillMaxWidth()) { LineChart(listOf(Series("cm", d.stats.map { it.date to it.height }, p.graph2)), emptyText = "Save your stats to see the chart") }
        Dim("All data is stored only on this device. ${d.sessions.size} sessions recorded.", Modifier.padding(top = 8.dp))
    }

    editing?.let { slot ->
        ColorDialog(slot.label, slot.get(prefs.colors), onDismiss = { editing = null }) { v ->
            app.undoable("${slot.label.substringBefore(" ·")} colour changed", NoticeKind.SUCCESS) { app.repo.setPrefs(prefs.copy(colors = slot.set(prefs.colors, v))) }; editing = null
        }
    }
    if (confirmReset) ConfirmDialog("Restore default colors?", "All 9 colours go back to their defaults.", confirm = "Restore", danger = false,
        onConfirm = { app.undoable("Default colours restored", NoticeKind.SUCCESS) { app.repo.setPrefs(prefs.copy(colors = AppColors())) }; confirmReset = false }, onDismiss = { confirmReset = false })
}

private fun startOfDay(t: Long): Long = Calendar.getInstance().apply {
    timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun hex(v: Long) = "#%06X".format(v and 0xFFFFFF)

@Composable
private fun NavRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, index: Int, onClick: () -> Unit) {
    val p = LocalPalette.current
    CardBox(Modifier.fillMaxWidth().entrance(index), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = p.accent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = p.text, style = MaterialTheme.typography.titleMedium)
                Dim(sub)
            }
            Icon(Icons.Filled.ChevronRight, null, tint = p.textDim)
        }
    }
}

@Composable
private fun ColorDialog(title: String, initial: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val p = LocalPalette.current
    var r by remember { mutableFloatStateOf(((initial shr 16) and 0xFF).toFloat()) }
    var g by remember { mutableFloatStateOf(((initial shr 8) and 0xFF).toFloat()) }
    var b by remember { mutableFloatStateOf((initial and 0xFF).toFloat()) }
    var hexText by remember { mutableStateOf(hex(initial)) }
    val current = Color(r.toInt(), g.toInt(), b.toInt())
    val presets = listOf(0xFF0D0F14, 0xFF111827, 0xFF1E1B2E, 0xFF6B7280, 0xFFEF4444, 0xFFF97316, 0xFFFACC15, 0xFF22C55E,
        0xFF14B8A6, 0xFF3B82F6, 0xFF6366F1, 0xFFA855F7, 0xFFEC4899, 0xFF40C4FF, 0xFFFF6E40, 0xFFFFFFFF)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surfaceHigh,
        title = { Text(title, color = p.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(current).border(1.dp, p.outline, RoundedCornerShape(12.dp)))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { c ->
                        Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Color(c)).border(1.dp, p.outline, RoundedCornerShape(8.dp))
                            .pressable {
                                r = ((c shr 16) and 0xFF).toFloat(); g = ((c shr 8) and 0xFF).toFloat(); b = (c and 0xFF).toFloat(); hexText = hex(c)
                            })
                    }
                }
                listOf(Triple("R", r, Color.Red), Triple("G", g, Color.Green), Triple("B", b, Color.Blue)).forEach { (lbl, v, c) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(lbl, color = p.textDim, modifier = Modifier.width(18.dp))
                        Slider(v, { nv ->
                            when (lbl) { "R" -> r = nv; "G" -> g = nv; else -> b = nv }
                            hexText = hex(Color(r.toInt(), g.toInt(), b.toInt()).toArgb().toLong())
                        }, valueRange = 0f..255f, colors = SliderDefaults.colors(thumbColor = c, activeTrackColor = c))
                    }
                }
                Field("Hex", hexText, { t ->
                    hexText = t
                    t.removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)?.let { v ->
                        r = ((v shr 16) and 0xFF).toFloat(); g = ((v shr 8) and 0xFF).toFloat(); b = (v and 0xFF).toFloat()
                    }
                })
            }
        },
        confirmButton = { TextButton(onClick = { onPick(current.toArgb().toLong() and 0xFFFFFFFFL) }) { Text("Use colour", color = p.accent2, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = p.textDim) } },
    )
}

@Composable
fun InjuriesScreen() {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val haptic = rememberHaptic()
    var deep by remember { mutableStateOf(false) }
    val purple = p.raw.purple.toInt()
    val colors = d.injuries.filterValues { it != Severity.OK }.mapValues { (_, s) ->
        when (s) {
            Severity.MILD -> BodyColors.lerpColor(purple, 0xFFFFFFFF.toInt(), 0.45f)
            Severity.MODERATE -> purple
            else -> BodyColors.lerpColor(purple, 0xFF000000.toInt(), 0.35f)
        }
    }
    fun cycle(id: String) {
        haptic(true)
        val next = d.injury(id).next()
        app.repo.update { dd -> dd.copy(injuries = if (next == Severity.OK) dd.injuries - id else dd.injuries + (id to next)) }
        val name = MuscleCatalog.name(id)
        app.notify(
            if (next == Severity.OK) "$name: healed" else "$name: ${next.label.lowercase()} injury · loads capped at ${(next.factor * 100).toInt()} %",
            if (next == Severity.OK) NoticeKind.SUCCESS else NoticeKind.WARN,
        )
    }
    Screen("Injuries", onBack = { app.nav.pop() }) {
        Dim("Tap a muscle to cycle OK → mild → moderate → severe → OK. Injured muscles turn purple everywhere in the app.")
        Box(Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(20.dp))) {
            Body3D(
                props = bodyProps(p, d).copy(colors = colors, deep = deep),
                modifier = Modifier.fillMaxWidth().height(420.dp),
            ) { id -> if (id != null) cycle(id) }
            DeepToggle(deep, Modifier.align(Alignment.TopEnd).padding(10.dp)) { deep = it }
        }
        val injured = d.injuries.filterValues { it != Severity.OK }
        SectionTitle("Injured muscles")
        if (injured.isEmpty()) Dim("No injuries. 💪")
        injured.entries.sortedBy { MuscleCatalog.name(it.key) }.forEachIndexed { i, (id, s) ->
            CardBox(Modifier.fillMaxWidth().entrance(i)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(MuscleCatalog.name(id), color = p.text, modifier = Modifier.weight(1f))
                    Chip(s.label, selected = true, color = p.accent) { cycle(id) }
                }
                Dim(when (s) {
                    Severity.MILD -> "Loads capped at 90 %. Train through it carefully; stop if pain rises."
                    Severity.MODERATE -> "Loads capped at 70 %, +30 s rest. Exercises that load it are on the \"Better skip\" list."
                    else -> "Loads capped at 50 %. Avoid exercises loading it and consider seeing a professional."
                    })
            }
        }
        if (injured.isNotEmpty()) SecondaryButton("Clear all injuries", Modifier.fillMaxWidth()) {
            app.undoable("Cleared ${injured.size} injur${if (injured.size == 1) "y" else "ies"}") { app.repo.update { it.copy(injuries = emptyMap()) } }
        }
        SectionTitle("How injuries are used")
        CardBox(Modifier.fillMaxWidth()) {
            Dim("• Load advice caps the weight: mild 90 %, moderate 70 %, severe 50 %.")
            Dim("• Rest timers add 30 s when a loaded muscle is injured.")
            Dim("• Today's ranking lists exercises to skip and marks routines PARTIAL or SKIP.")
            Dim("• The weekly plan warns about days that load injured muscles.")
        }
    }
}

