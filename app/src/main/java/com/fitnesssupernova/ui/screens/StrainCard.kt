package com.fitnesssupernova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.data.Gear
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.MovementStrain
import com.fitnesssupernova.engine.fmt1
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.ui.NoticeKind
import com.fitnesssupernova.ui.notify
import com.fitnesssupernova.ui.undoable
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.Chip
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.SecondaryButton
import com.fitnesssupernova.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * How the movement and the weight load each muscle: the work per rep and its split between the muscles,
 * from the same muscle-length model that makes them bulge. Can replace the exercise's hand-set shares.
 */
@Composable
fun StrainFromMovementCard(ex: Exercise) {
    val m = ex.movement ?: return
    if (ex.type != ExType.WEIGHTS || m.keys.size < 2) return
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val rig = d.rig(ex)
    val prof by produceState<MovementStrain.Profile?>(null, m, rig) { value = withContext(Dispatchers.Default) { MovementStrain.profile(m, rig) } }
    val last = remember(d.sessions, ex.id) { Engine.lastEntry(d, ex.id)?.second?.sets?.maxOfOrNull { it.weight } ?: 0.0 }
    var weight by remember(ex.id, last) { mutableDoubleStateOf(last) }
    val step = d.weightStep(ex)

    SectionTitle("Strain from the movement")
    CardBox(Modifier.fillMaxWidth()) {
        val pr = prof
        if (pr == null) { Dim("Working it out…"); return@CardBox }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (weight <= 0) "Body weight only" else "${fmt1(weight)} kg", color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Chip("−") { weight = Gear.stepDown(weight, step) }
            Chip("+") { weight = Gear.stepUp(weight, step) }
        }
        val load = rig.load(weight)
        if (load != weight) Dim("With your equipment, ${fmt1(weight)} kg logged moves ${fmt1(load)} kg.")
        val rep = pr.perRep(load, d.bodyMass, ex.unilateral)
        val total = rep.values.sum()
        val simple = if (load <= 0) Engine.BODYWEIGHT_SHARE * d.bodyMass else load
        if (total < .1 * simple) {
            Dim("This movement does almost no work against the weight (a hold, or a machine the hands don't move), so the exercise keeps its own muscle shares.")
            return@CardBox
        }
        Dim("Per rep the weight travels ${MovementStrain.metres(pr.loadPath)} up" +
            (if (pr.bodyPath > .02) " and your body ${MovementStrain.metres(pr.bodyPath)}" else "") +
            ". Strain per rep: ${fmt1((total * 10).roundToInt() / 10.0)} (the simple model gives ${fmt1(simple)}).")
        val shares = pr.shares(load, d.bodyMass, ex.unilateral)
        val top = shares.entries.take(8)
        val max = top.maxOfOrNull { it.value } ?: 1
        top.forEach { (id, s) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(MuscleCatalog.get(id)?.name ?: id, color = p.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(130.dp))
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(p.textDim.copy(alpha = .15f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(s / max.toFloat()).clip(RoundedCornerShape(5.dp)).background(p.accent))
                }
                Text("$s %", color = p.accent2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(44.dp))
                val own = ex.strain[id]
                Text(own?.let { "($it)" } ?: "(new)", color = p.textDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(44.dp))
            }
        }
        Dim("Work against the weight goes to the muscles that shorten while it rises and, at half weight, to those that lengthen while it comes down, by how much they move and how big they are. In brackets: this exercise's own shares." +
            if (d.prefs.movementStrain) " Logged sets count the movement's work, shared between this exercise's own muscles in these proportions; use the button to count all of them." else "")
        if (shares != ex.strain) SecondaryButton("Use these as the exercise's muscle shares", Modifier.fillMaxWidth()) {
            app.undoable("${ex.name} now uses the movement's ${shares.size} muscle shares", NoticeKind.SUCCESS) { app.repo.upsertExercise(ex.copy(strain = shares)) }
        }
    }
}
