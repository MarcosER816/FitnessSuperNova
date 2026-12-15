@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fitnesssupernova.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.data.Equipment
import com.fitnesssupernova.data.Gear
import com.fitnesssupernova.data.newId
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
import com.fitnesssupernova.ui.components.PrimaryButton
import com.fitnesssupernova.ui.components.Screen
import com.fitnesssupernova.ui.components.SecondaryButton
import com.fitnesssupernova.ui.components.SectionTitle
import com.fitnesssupernova.ui.components.entrance
import kotlin.math.roundToInt

/** Settings → My equipment: the user's own pieces, grouped by kind. */
@Composable
fun EquipmentListScreen() {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    Screen("My equipment", onBack = { app.nav.pop() }) {
        Dim("Set up the equipment you train with. Each exercise's movement can then use your own pieces: " +
            "the bench's height, the cable's pulleys and ratio, whether you log dumbbells per hand or the bar's weight. " +
            "The 3D movement is drawn with them, and the strain counts the load your body really moves.")
        if (d.equipment.isEmpty()) Dim("Nothing yet: movements use generic equipment.")
        var i = 0
        Gear.kinds.forEach { kind ->
            val mine = d.equipment.filter { it.kind == kind.id }
            if (mine.isEmpty()) return@forEach
            SectionTitle(kind.label)
            mine.forEach { e ->
                val users = d.exercises.count { ex -> ex.movement?.gear?.values?.contains(e.id) == true }
                CardBox(Modifier.fillMaxWidth().entrance(i++), onClick = { app.nav.push(Route.EquipmentEdit(e.id, e.kind)) }) {
                    Text(e.name, color = p.text, style = MaterialTheme.typography.titleMedium)
                    Dim(Gear.summary(e))
                    Dim(if (users == 0) "Not used by any exercise yet" else "Used by $users exercise${if (users == 1) "" else "s"}", color = p.accent2)
                }
            }
        }
        SectionTitle("Add")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Gear.kinds.forEach { k -> Chip("+ ${k.label}", color = p.accent) { app.nav.push(Route.EquipmentEdit(null, k.id)) } }
        }
    }
}

/** Creates or edits one piece of equipment: its name and its kind's settings. */
@Composable
fun EquipmentEditScreen(route: Route.EquipmentEdit) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val kind = Gear.kind(route.kind)
    if (kind == null) { Screen("Equipment", onBack = { app.nav.pop() }) { Dim("Unknown kind of equipment.") }; return }
    if (route.draft == null) {
        route.draft = route.id?.let { id -> d.equipment.firstOrNull { it.id == id } }
            ?: Equipment(newId(), "My " + kind.label.lowercase().let { if (d.equipment.any { e -> e.kind == kind.id }) "$it ${d.equipment.count { e -> e.kind == kind.id } + 1}" else it }, kind.id)
    }
    val e = route.draft!!
    val isNew = route.id == null
    var confirmDelete by remember { mutableStateOf(false) }

    Screen(if (isNew) "New ${kind.label.lowercase()}" else e.name, onBack = { app.nav.pop() }) {
        Field("Name", e.name, { route.draft = e.copy(name = it) }, Modifier.fillMaxWidth(), error = if (e.name.isBlank()) "Give it a name" else null)
        if (kind.help.isNotEmpty()) Dim(kind.help)
        SectionTitle("Settings")
        CardBox(Modifier.fillMaxWidth()) {
            kind.settings.forEach { s ->
                if (s.toggle) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.label, color = p.text, modifier = Modifier.weight(1f))
                    Switch(e.on(s.key), { route.draft = e.copy(settings = e.settings + (s.key to if (it) 1.0 else 0.0)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
                } else Column {
                    val v = e[s.key]
                    fun set(nv: Double) {
                        val snapped = (Math.round(nv / s.step) * s.step).coerceIn(s.min, s.max)
                        route.draft = e.copy(settings = e.settings + (s.key to (snapped * 1000).roundToInt() / 1000.0))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.label, color = p.text, modifier = Modifier.weight(1f))
                        Text(Gear.fmt(v) + if (s.unit == ":1") ":1" else " ${s.unit}", color = p.accent2, fontWeight = FontWeight.Bold)
                        Chip("−") { set(v - s.step) }
                        Chip("+") { set(v + s.step) }
                    }
                    Slider(
                        value = v.toFloat(), valueRange = s.min.toFloat()..s.max.toFloat(), onValueChange = { set(it.toDouble()) },
                        colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent),
                    )
                }
            }
            if (kind.step != null) Column {
                val usual = d.prefs.gearSteps[kind.id] ?: kind.step
                val own = e.settings[Gear.STEP]
                Text("Weight step", color = p.text)
                Dim("How much the weight goes up or down with this piece (its smallest plates, the next dumbbell pair, one plate of the stack).")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Usual (${Gear.fmt(usual)} kg)", selected = own == null) { route.draft = e.copy(settings = e.settings - Gear.STEP) }
                    Gear.stepChoices.forEach { s ->
                        Chip("${Gear.fmt(s)} kg", selected = own == s, color = p.accent2) { route.draft = e.copy(settings = e.settings + (Gear.STEP to s)) }
                    }
                }
            }
            Gear.example(e)?.let { Text(it, color = p.accent2, fontWeight = FontWeight.Bold) }
            if (e.settings.isNotEmpty()) Chip("Reset to standard") { route.draft = e.copy(settings = emptyMap()) }
        }
        val users = d.exercises.filter { ex -> ex.movement?.gear?.values?.contains(e.id) == true }
        if (users.isNotEmpty()) {
            SectionTitle("Used by")
            Dim(users.joinToString(", ") { it.name })
        } else Dim("Pick it in an exercise's movement editor, under Equipment.")
        PrimaryButton(if (isNew) "Add" else "Save", Modifier.fillMaxWidth(), enabled = e.name.isNotBlank()) {
            app.repo.upsertEquipment(e.copy(name = e.name.trim()))
            app.notify((if (isNew) "Added" else "Saved") + " \"${e.name.trim()}\"" + Gear.example(e)?.let { " · $it" }.orEmpty() +
                if (users.isNotEmpty()) " · ${users.size} movement${if (users.size == 1) "" else "s"} updated" else "")
            app.nav.pop()
        }
        if (!isNew) SecondaryButton("Delete", Modifier.fillMaxWidth(), color = p.danger) { confirmDelete = true }
    }
    if (confirmDelete) ConfirmDialog(
        "Delete \"${e.name}\"?",
        "Exercises that use it go back to generic equipment.",
        onConfirm = { confirmDelete = false; app.undoable("Deleted \"${e.name}\"") { app.repo.deleteEquipment(e.id) }; app.nav.pop() },
        onDismiss = { confirmDelete = false },
    )
}
