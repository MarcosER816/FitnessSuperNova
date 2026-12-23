package com.fitnesssupernova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.gl.Avatar
import com.fitnesssupernova.gl.AvatarEditor
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.Chip
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.Field
import com.fitnesssupernova.ui.components.PrimaryButton
import com.fitnesssupernova.ui.components.SecondaryButton
import com.fitnesssupernova.ui.components.Screen
import com.fitnesssupernova.ui.components.SectionTitle
import com.fitnesssupernova.ui.components.pressable
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private enum class AvatarTab(val key: String, val label: String) {
    BUILD("build", "Build"), POSE("pose", "Pose"), MUSCLES("mus", "Muscles"), LOOK("look", "Look")
}

/**
 * The user's own avatar. The figure is the avatar page (in its editor mode: layers, views, the selected muscle and the
 * joint dots over it); the panel under it is the app's: build, pose, muscles and look, run through [Avatar.ed].
 * Every 3D view in the app shows the result, and it is saved as it changes.
 */
@Composable
fun AvatarScreen() {
    val app = LocalApp.current
    val d = appData()
    var tab by rememberSaveable { mutableStateOf(AvatarTab.BUILD) }
    val st = Avatar.ed
    LaunchedEffect(tab, st == null) { if (st != null) Avatar.ed("tab", tab.key) }
    Screen("My avatar", onBack = { app.nav.pop() }, scroll = false) {
        AvatarEditor(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(20.dp)), colors = d.prefs.colors)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AvatarTab.entries.forEach { t -> Chip(t.label, selected = tab == t) { tab = t } }
        }
        Column(Modifier.fillMaxWidth().weight(1.15f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (st == null) Dim("The editor opens when the body is ready…")
            else when (tab) {
                AvatarTab.BUILD -> BuildTab(st)
                AvatarTab.POSE -> PoseTab(st)
                AvatarTab.MUSCLES -> MusclesTab(st)
                AvatarTab.LOOK -> LookTab(st)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun JSONObject.strings(k: String): List<String> = optJSONArray(k)?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList()
private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k).ifEmpty { null }
private fun JSONObject.tog(id: String): Pair<Boolean, Boolean> = optJSONObject("tog")?.optJSONArray(id)?.let { it.optBoolean(0) to it.optBoolean(1) } ?: (false to false)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

/** one of the editor's sliders, as the page describes it (label, range, value and its text) */
@Composable
private fun EdSlider(st: JSONObject, id: String) {
    val s = st.optJSONObject("sl")?.optJSONObject(id) ?: return
    if (s.optBoolean("h")) return
    val p = LocalPalette.current
    val min = s.optDouble("min", 0.0).toFloat()
    val max = s.optDouble("max", 100.0).toFloat()
    var drag by remember(id) { mutableStateOf<Float?>(null) }
    var sent by remember(id) { mutableStateOf<Int?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(s.optString("l"), Modifier.width(104.dp), color = p.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
        Slider(
            value = (drag ?: s.optDouble("v").toFloat()).coerceIn(min, max),
            onValueChange = { v ->
                val first = drag == null
                drag = v
                val r = v.roundToInt()
                if (first || r != sent) { sent = r; Avatar.ed("sl", mapOf("id" to id, "v" to r, "first" to first)) }
            },
            onValueChangeFinished = { drag = null; sent = null },
            valueRange = min..max,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent),
        )
        Text(s.optString("t"), Modifier.width(64.dp).padding(start = 8.dp), color = p.textDim, style = MaterialTheme.typography.bodySmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun SliderCard(st: JSONObject, ids: List<String>) {
    if (ids.none { st.optJSONObject("sl")?.has(it) == true }) return
    CardBox(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
        ids.forEach { EdSlider(st, it) }
    }
}

@Composable
private fun Toggle(st: JSONObject, id: String, label: String) {
    val (on, shown) = st.tog(id)
    if (shown) Chip(label, selected = on) { Avatar.ed("tog", id) }
}

@Composable
private fun BuildTab(st: JSONObject) {
    val fem = st.optBoolean("fem")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Male", selected = !fem, modifier = Modifier.weight(1f)) { Avatar.ed("sex", "m") }
        Chip("Female", selected = fem, modifier = Modifier.weight(1f)) { Avatar.ed("sex", "f") }
    }
    val body = st.str("body")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        st.strings("bodies").forEach { b -> Chip(b, selected = b == body) { Avatar.ed("body", b) } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PrimaryButton("Randomize", Modifier.weight(1f)) { Avatar.ed("rand") }
        SecondaryButton("Undo", Modifier.weight(1f), enabled = st.optBoolean("undo")) { Avatar.ed("undo") }
    }
    SliderCard(st, listOf("mass", "fat", "place", "bust"))
    st.str("kg")?.let { Dim(it) }
    SectionTitle("Frame")
    SliderCard(st, st.strings("frame"))
    SectionTitle("Muscle by region")
    SliderCard(st, st.strings("reg"))
}

@Composable
private fun PoseTab(st: JSONObject) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        st.strings("poses").forEach { k -> Chip(k) { Avatar.ed("pose", k) } }
    }
    SectionTitle("Movements")
    val move = st.str("move")
    Chips { st.strings("moves").forEach { k -> Chip(k, selected = k == move) { Avatar.ed("move", k) } } }
    SliderCard(st, listOf("kg", "spd", "tense"))
    val top = st.optJSONArray("top") ?: JSONArray()
    if (top.length() > 0) {
        SectionTitle("Working hardest now")
        CardBox(Modifier.fillMaxWidth()) {
            for (i in 0 until top.length()) {
                val t = top.optJSONArray(i) ?: continue
                EffortRow(t.optString(1), t.optDouble(2)) { Avatar.ed("select", t.optString(0)) }
            }
        }
    }
    SectionTitle("Joints")
    Chips {
        Toggle(st, "tPose", "Show joints")
        Toggle(st, "tMir", "Mirror sides")
        Chip("Reset pose") { Avatar.ed("rest") }
    }
    Dim("Drag a blue dot on the figure, or pick a joint here.")
    val joints = Avatar.edCat?.optJSONArray("joints")
    val cur = st.optInt("joint", -1)
    if (joints != null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 0 until joints.length()) {
            val j = joints.optJSONArray(i) ?: continue
            Chip(j.optString(1), selected = j.optInt(0) == cur) { Avatar.ed("joint", j.optInt(0)) }
        }
    }
    SliderCard(st, st.strings("axes"))
    st.str("why")?.let { Text(it, color = p.warn, style = MaterialTheme.typography.bodySmall) }
}

/** a muscle and how hard it works (0..1), coloured from rest to full effort */
@Composable
private fun EffortRow(name: String, w: Double, onClick: (() -> Unit)? = null) {
    val p = LocalPalette.current
    val c = when {
        w < .15 -> androidx.compose.ui.graphics.Color(0xFF7F7FA0)
        w < .4 -> androidx.compose.ui.graphics.Color(0xFFC2496A)
        w < .7 -> androidx.compose.ui.graphics.Color(0xFFEE6F3C)
        else -> androidx.compose.ui.graphics.Color(0xFFFFC95E)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1f), color = p.text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.width(90.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.surfaceHigh)) {
            Box(Modifier.fillMaxWidth(w.toFloat().coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c))
        }
        Text("${(w * 100).roundToInt()} %", Modifier.width(48.dp), color = p.textDim, style = MaterialTheme.typography.bodySmall,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun MusclesTab(st: JSONObject) {
    val p = LocalPalette.current
    val s = st.optJSONObject("sel")
    CardBox(Modifier.fillMaxWidth()) {
        if (s == null) {
            Text("Pick a muscle", color = p.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Dim("Tap one on the figure or in the list to see what it does and how hard it is working. Both sides light up together. Flex tenses it without moving.")
            val held = st.strings("held")
            if (held.isNotEmpty()) {
                Dim("Flexed now: ${held.joinToString()}.")
                Chip("Relax all") { Avatar.ed("relax") }
            }
        } else {
            Text(s.optString("name"), color = p.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Dim(s.optString("group"))
            s.str("list")?.let { Text(it, color = p.text, style = MaterialTheme.typography.bodyMedium) }
            if (s.optBoolean("own")) {
                EdSlider(st, "own")
                EffortRow("Max here", s.optDouble("room"))
                Dim(s.str("best")?.let { "The pose sets the maximum. This muscle flexes hardest with $it." }
                    ?: "The pose sets the maximum: a muscle that is already short flexes hardest.")
                val side = s.optString("side", "B")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("L" to "Left", "B" to "Both sides", "R" to "Right").forEach { (k, l) ->
                        Chip(l, selected = side == k, modifier = Modifier.weight(1f)) { Avatar.ed("side", k) }
                    }
                }
                Chips {
                    if (s.str("best") != null) Chip("Go to its best pose") { Avatar.ed("best") }
                    Chip("Relax all") { Avatar.ed("relax") }
                }
            }
            if (s.has("work") && !s.optBoolean("ten")) {
                EffortRow("Effort", s.optDouble("work"))
                val len = s.optDouble("len", 1.0)
                Row {
                    Text("Length", Modifier.weight(1f), color = p.text, style = MaterialTheme.typography.bodyMedium)
                    Dim("${(len * 100).roundToInt()} %" + when { len > 1.04 -> ", stretched"; len < .96 -> ", shortened"; else -> ", at rest" })
                }
            }
            listOf("action" to "Action", "attach" to "Attaches", "train" to "Train it").forEach { (k, l) ->
                s.str(k)?.let { v ->
                    Row {
                        Text(l, Modifier.width(80.dp), color = p.textDim, style = MaterialTheme.typography.bodySmall)
                        Text(v, Modifier.weight(1f), color = p.text, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Chip("Clear selection") { Avatar.ed("clear") }
        }
    }
    Chips {
        Toggle(st, "tIso", "Isolate")
        Chip("Hide selected") { Avatar.ed("hide") }
        Chip(if (st.optInt("hidden") > 0) "Show all (${st.optInt("hidden")} hidden)" else "Show all") { Avatar.ed("showAll") }
    }
    var q by rememberSaveable { mutableStateOf("") }
    Field("Search muscles", q, { q = it }, Modifier.fillMaxWidth())
    val cat = Avatar.edCat?.optJSONArray("groups") ?: return
    val work = st.optJSONObject("work")
    val selIds = s?.optJSONArray("ids")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()
    var any = false
    for (gi in 0 until cat.length()) {
        val g = cat.optJSONObject(gi) ?: continue
        val name = g.optString("g")
        val ms = g.optJSONArray("m") ?: continue
        val rows = (0 until ms.length()).mapNotNull { ms.optJSONArray(it) }
            .filter { m -> q.isBlank() || "${m.optString(1)} $name".contains(q.trim(), ignoreCase = true) }
        if (rows.isEmpty()) continue
        any = true
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(name, Modifier.weight(1f))
            Text("Select group", Modifier.pressable { Avatar.ed("group", name) }.padding(6.dp),
                color = p.accent2, style = MaterialTheme.typography.labelLarge)
        }
        CardBox(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
            rows.forEach { m ->
                val id = m.optString(0)
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (id in selIds) p.accent2.copy(alpha = .22f) else androidx.compose.ui.graphics.Color.Transparent)) {
                    if (m.optBoolean(2)) Text(m.optString(1), Modifier.fillMaxWidth().pressable { Avatar.ed("select", id) }.padding(vertical = 8.dp),
                        color = p.textDim, style = MaterialTheme.typography.bodyMedium)
                    else EffortRow(m.optString(1), work?.optDouble(id) ?: 0.0) { Avatar.ed("select", id) }
                }
            }
        }
    }
    if (!any) Dim("No muscle matches that search.")
}

@Composable
private fun LookTab(st: JSONObject) {
    val layer = st.optString("layer")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("muscle" to "Muscles", "fat" to "Fat", "skin" to "Skin").forEach { (k, l) ->
            Chip(l, selected = layer == k, modifier = Modifier.weight(1f)) { Avatar.ed("layer", k) }
        }
    }
    Chips {
        Toggle(st, "tHalf", "Half and half")
        Toggle(st, "tBr", "Breast tissue")
        Toggle(st, "tLine", "Skin outline")
        Toggle(st, "tEff", "Effort colours")
        Toggle(st, "tFib", "Fiber detail")
        Toggle(st, "tSh", "Shadows")
    }
    SliderCard(st, listOf("tone", "laz", "lel"))
    Dim("Proportions are idealized and the effort shown is an estimate for holding each position still, not medical data.")
}
