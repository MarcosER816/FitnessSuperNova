package com.fitnesssupernova.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.engine.DAY
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.Level
import com.fitnesssupernova.engine.MuscleStatus
import com.fitnesssupernova.engine.Planner
import com.fitnesssupernova.gl.BodyProps
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.Palette
import com.fitnesssupernova.ui.Route
import com.fitnesssupernova.ui.components.ConfirmDialog
import com.fitnesssupernova.ui.components.Dot

@Composable
fun appData(): AppData {
    val d by LocalApp.current.repo.data.collectAsStateWithLifecycle()
    return d
}

fun levelColors(p: Palette, statuses: Map<String, MuscleStatus>): Map<String, Int> =
    statuses.mapValues { (_, s) -> p.levelArgb(s.level).toInt() }

fun bodyProps(p: Palette, d: AppData) = BodyProps(
    defaultColor = d.prefs.colors.grey.toInt(),
    background = d.prefs.colors.background.toInt(),
    blinkColor = d.prefs.colors.blue.toInt(),
)

/** Chip on a 3D view that peels away the superficial muscles. */
@Composable
fun DeepToggle(deep: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    com.fitnesssupernova.ui.components.Chip(
        if (deep) "Deep layer ✓" else "Deep layer", selected = deep, modifier = modifier,
    ) { onChange(!deep) }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun Legend() {
    val p = LocalPalette.current
    val items = listOf(
        Level.GREY to "No data", Level.RED to "Under-trained / >14 d", Level.YELLOW to "Low", Level.GREEN to "Good",
        Level.BLUE to "Ideal band", Level.PURPLE to "Too much / resting / injured",
    )
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach { (l, t) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(p.level(l))
                Text("  $t", color = p.textDim, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

enum class Range(val label: String, val days: Int) { MONTH("Last month", 31), YEAR("Year", 365) }

/** Weekly buckets ending now: list of (bucket start, value). */
fun weekly(d: AppData, range: Range, now: Long = System.currentTimeMillis(), value: (List<com.fitnesssupernova.data.Session>) -> Double?): List<Pair<Long, Double>> {
    val weeks = (range.days + 6) / 7
    val start = now - weeks * 7 * DAY
    return (0 until weeks).mapNotNull { k ->
        val a = start + k * 7 * DAY
        val b = a + 7 * DAY
        val ss = d.sessions.filter { it.end in a until b }
        value(ss)?.let { (a + 3 * DAY) to it }
    }
}

/**
 * Starts a routine: checks recovery first. If any loaded muscle is still resting, shows the
 * list with dates and a "Start anyway" option. Returns a function to call with a routine id.
 */
@Composable
fun rememberStarter(): (String) -> Unit {
    val app = LocalApp.current
    var pending by remember { mutableStateOf<String?>(null) }
    val d = appData()
    pending?.let { id ->
        val r = d.routine(id)
        val resting = if (r != null) Planner.restingMuscles(d, r) else emptyList()
        ConfirmDialog(
            title = "Some muscles are still resting",
            text = resting.joinToString("\n") { "• ${MuscleCatalog.name(it.muscleId)}: ${it.text()}" },
            confirm = "Start anyway",
            danger = true,
            onConfirm = { pending = null; app.nav.push(Route.Advice(id, startAfter = true)) },
            onDismiss = { pending = null },
        )
    }
    return remember(app) {
        { id: String ->
            val data = app.repo.value
            val r = data.routine(id)
            if (r != null) {
                if (Planner.restingMuscles(data, r).isNotEmpty()) pending = id
                else app.nav.push(Route.Advice(id, startAfter = true))
            }
        }
    }
}

@Composable
fun RangeChips(range: Range, onChange: (Range) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Range.entries.forEach { r -> com.fitnesssupernova.ui.components.Chip(r.label, selected = r == range) { onChange(r) } }
    }
}

fun statuses(d: AppData) = Engine.allStatuses(d)
