package com.fitnesssupernova.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.MuscleGroup
import com.fitnesssupernova.data.Transfer
import com.fitnesssupernova.data.newId
import com.fitnesssupernova.engine.DAY
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.fmt1
import com.fitnesssupernova.gl.BodyRenderer
import com.fitnesssupernova.gl.Body3D
import com.fitnesssupernova.ui.LocalApp
import com.fitnesssupernova.ui.NoticeKind
import com.fitnesssupernova.ui.notify
import com.fitnesssupernova.ui.undoable
import com.fitnesssupernova.ui.LocalPalette
import com.fitnesssupernova.ui.Route
import com.fitnesssupernova.ui.components.BarChart
import com.fitnesssupernova.ui.components.CardBox
import com.fitnesssupernova.ui.components.Chip
import com.fitnesssupernova.ui.components.ConfirmDialog
import com.fitnesssupernova.ui.components.DangerButton
import com.fitnesssupernova.ui.components.Dim
import com.fitnesssupernova.ui.components.Field
import com.fitnesssupernova.ui.components.Grid
import com.fitnesssupernova.ui.components.LineChart
import com.fitnesssupernova.ui.components.LocalImage
import com.fitnesssupernova.ui.components.PrimaryButton
import com.fitnesssupernova.ui.components.Screen
import com.fitnesssupernova.ui.components.SecondaryButton
import com.fitnesssupernova.ui.components.SectionTitle
import com.fitnesssupernova.ui.components.Series
import com.fitnesssupernova.ui.components.entrance
import com.fitnesssupernova.ui.components.pressable
import com.fitnesssupernova.ui.components.rememberHaptic
import com.fitnesssupernova.util.copyToClipboard
import com.fitnesssupernova.util.importImage
import com.fitnesssupernova.util.nameError
import com.fitnesssupernova.util.readClipboard
import com.fitnesssupernova.util.safeFileName
import com.fitnesssupernova.util.shareText
import com.fitnesssupernova.util.toast

@Composable
fun ExercisesHome() {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    Screen("Exercises", actions = {
        Chip("Import JSON", onClick = { app.nav.push(Route.ExerciseImport()) })
    }) {
        // filter by type: all, lifts, cardio or warm-ups
        var only by rememberSaveable { mutableStateOf<ExType?>(null) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("All", selected = only == null) { only = null }
            ExType.entries.forEach { t -> if (d.exercises.any { it.type == t }) Chip(t.plural, selected = only == t) { only = if (only == t) null else t } }
        }
        val tiles: List<Exercise?> = listOf<Exercise?>(null) + d.exercises.filter { only == null || it.type == only }.sortedBy { it.name.lowercase() }
        Grid(tiles) { i, ex ->
            if (ex == null) {
                Column(
                    Modifier.fillMaxWidth().aspectRatio(0.9f).entrance(0).clip(RoundedCornerShape(18.dp))
                        .border(1.5.dp, p.accent.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                        .pressable { app.nav.push(Route.ExerciseInfo(null)) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Filled.Add, null, tint = p.accent, modifier = Modifier.size(36.dp))
                    Text("New exercise", color = p.text, style = MaterialTheme.typography.labelLarge)
                }
            } else ExerciseTile(ex, Modifier.entrance(i)) { app.nav.push(Route.ExerciseDetail(ex.id)) }
        }
    }
}

fun typeIcon(t: ExType) = when (t) {
    ExType.CARDIO -> Icons.AutoMirrored.Filled.DirectionsRun
    ExType.WARMUP -> Icons.Filled.SelfImprovement
    ExType.STRETCH -> Icons.Filled.AccessibilityNew
    ExType.WEIGHTS -> Icons.Filled.FitnessCenter
}

@Composable
fun ExerciseTile(ex: Exercise, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier.fillMaxWidth().aspectRatio(0.9f).clip(RoundedCornerShape(18.dp)).background(p.surface)
            .border(1.dp, p.outline, RoundedCornerShape(18.dp)).pressable(onClick = onClick),
    ) {
        LocalImage(ex.image, Modifier.fillMaxWidth().weight(1f).background(p.surfaceHigh)) {
            Icon(typeIcon(ex.type), null,
                tint = p.accent.copy(alpha = 0.8f), modifier = Modifier.size(40.dp))
        }
        Column(Modifier.padding(10.dp)) {
            Text(ex.name, color = p.text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val top = ex.strain.maxByOrNull { it.value }?.key?.let { MuscleCatalog.name(it) } ?: "No muscles yet"
            Dim((if (ex.type != ExType.WEIGHTS) "${ex.type.label} · " else "") + top + if (ex.unilateral) " · 1 side" else "", Modifier)
        }
    }
}

@Composable
fun ExerciseDetailScreen(exerciseId: String) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val d = appData()
    val ex = d.exercise(exerciseId)
    if (ex == null) { Screen("Exercise", onBack = { app.nav.pop() }) { Dim("This exercise was deleted.") }; return }
    var range by rememberSaveable { mutableStateOf(Range.MONTH) }
    var confirmDelete by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    Screen(ex.name, onBack = { app.nav.pop() }) {
        if (ex.image != null) LocalImage(ex.image, Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(18.dp)))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(ex.type.label, selected = true)
            if (ex.unilateral) Chip("Unilateral", selected = true, color = p.accent2)
        }
        if (ex.desc.isNotBlank()) Text(ex.desc, color = p.text, style = MaterialTheme.typography.bodyMedium)
        if (ex.movement != null) Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(20.dp))) {
            MovementView(ex, Modifier.fillMaxWidth().height(300.dp))
            Chip("Edit movement", modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)) { app.nav.push(Route.ExerciseMovement(ex.id)) }
        } else SecondaryButton("Add a movement (3D animation)", Modifier.fillMaxWidth()) { app.nav.push(Route.ExerciseMovement(ex.id)) }
        StrainFromMovementCard(ex)
        RangeChips(range) { range = it }
        val from = now - range.days * DAY
        val entries = { ss: List<com.fitnesssupernova.data.Session> -> ss.flatMap { s -> s.entries.filter { it.exerciseId == ex.id } } }
        if (ex.type != ExType.CARDIO) {
            if (!ex.type.timed) {
                SectionTitle("Max weight per week")
                CardBox(Modifier.fillMaxWidth()) {
                    LineChart(listOf(Series("kg", weekly(d, range, now) { ss -> entries(ss).flatMap { it.sets }.maxOfOrNull { it.weight } }, p.graph1)), xMin = from, xMax = now)
                }
            }
            SectionTitle(if (ex.type.timed) "Longest hold per week (s)" else "Most reps in a set per week")
            CardBox(Modifier.fillMaxWidth()) {
                LineChart(listOf(Series("reps", weekly(d, range, now) { ss -> entries(ss).flatMap { it.sets }.maxOfOrNull { it.reps.toDouble() } }, p.graph2)), xMin = from, xMax = now)
            }
        } else {
            SectionTitle("Longest time per week (min)")
            CardBox(Modifier.fillMaxWidth()) {
                LineChart(listOf(Series("min", weekly(d, range, now) { ss -> entries(ss).maxOfOrNull { it.minutes } }, p.graph1)), xMin = from, xMax = now)
            }
            SectionTitle("Highest intensity per week")
            CardBox(Modifier.fillMaxWidth()) {
                LineChart(listOf(
                    Series("Intensity 1–10", weekly(d, range, now) { ss -> entries(ss).maxOfOrNull { Engine.cardioIntensity(it.intensity, it.kmh) } }, p.graph2),
                    Series("km/h", weekly(d, range, now) { ss -> entries(ss).mapNotNull { it.kmh }.maxOrNull() }, p.graph1),
                ), xMin = from, xMax = now)
            }
        }
        SectionTitle("Muscles used")
        CardBox(Modifier.fillMaxWidth()) {
            if (ex.strain.isEmpty()) Dim("No muscles set yet — tap \"Edit muscles\".")
            BarChart(ex.strain.entries.sortedByDescending { it.value }.map { MuscleCatalog.name(it.key) to it.value.toDouble() }) { p.accent2 }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Edit info", Modifier.weight(1f)) { app.nav.push(Route.ExerciseInfo(ex.id)) }
            SecondaryButton("Edit muscles", Modifier.weight(1f)) { app.nav.push(Route.ExerciseMuscles(ex.id)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Copy JSON", Modifier.weight(1f)) { copyToClipboard(ctx, ex.name, Transfer.exerciseToJson(ex)) }
            SecondaryButton("Share JSON", Modifier.weight(1f)) { shareText(ctx, ex.name, Transfer.exerciseToJson(ex), safeFileName(ex.name) + ".json") }
        }
        DangerButton("Delete exercise", Modifier.fillMaxWidth()) { confirmDelete = true }
    }
    if (confirmDelete) ConfirmDialog(
        "Delete \"${ex.name}\"?",
        "It will be removed from every routine. Past sessions keep their history.",
        onConfirm = {
            confirmDelete = false; app.nav.pop()
            val inRoutines = d.routines.count { r -> r.items.any { it.exerciseId == ex.id } }
            app.undoable("Deleted \"${ex.name}\"" + if (inRoutines > 0) " and removed it from $inRoutines routine${if (inRoutines == 1) "" else "s"}" else "") { app.repo.deleteExercise(ex.id) }
            com.fitnesssupernova.anim.MotionStore.delete(ctx, ex.id)
        },
        onDismiss = { confirmDelete = false },
    )
}

@Composable
fun ExerciseInfoScreen(route: Route.ExerciseInfo) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val d = appData()
    val existing = route.exerciseId?.let { d.exercise(it) }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var desc by rememberSaveable { mutableStateOf(existing?.desc ?: "") }
    var image by rememberSaveable { mutableStateOf(existing?.image) }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: ExType.WEIGHTS) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importImage(ctx, uri)?.let { image = it } ?: app.notify("Couldn't read that image", NoticeKind.ERROR)
    }
    val err = nameError(name, d.exercises.filter { it.id != route.exerciseId }.map { it.name })
    Screen(if (existing == null) "New exercise" else "Edit info", onBack = { app.nav.pop() }) {
        Field("Name", name, { name = it }, error = if (tried || name.isNotEmpty()) err else null)
        Field("Description", desc, { desc = it }, singleLine = false, minLines = 3)
        SectionTitle("Type")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExType.entries.forEach { t -> Chip(t.label, selected = type == t) { type = t } }
        }
        SectionTitle("Image (optional)")
        Box(
            Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(18.dp)).background(p.surface)
                .border(1.dp, p.outline, RoundedCornerShape(18.dp))
                .pressable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            contentAlignment = Alignment.Center,
        ) {
            LocalImage(image, Modifier.fillMaxSize()) { Dim("Tap to pick an image") }
        }
        if (image != null) SecondaryButton("Remove image", Modifier.fillMaxWidth()) { image = null }
        PrimaryButton(if (existing == null) "Next: muscles" else "Save", Modifier.fillMaxWidth()) {
            tried = true
            if (err != null) return@PrimaryButton
            if (existing == null) {
                val e = Exercise(id = newId(), name = name.trim(), desc = desc.trim(), image = image, type = type)
                app.repo.upsertExercise(e)
                app.notify("Created \"${e.name}\": now pick the muscles it works")
                app.nav.replace(Route.ExerciseMuscles(e.id, afterCreate = true))
            } else {
                app.repo.upsertExercise(existing.copy(name = name.trim(), desc = desc.trim(), image = image, type = type))
                app.notify("Saved \"${name.trim()}\"")
                app.nav.pop()
            }
        }
    }
}

@Composable
fun ExerciseMusclesScreen(route: Route.ExerciseMuscles) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val ex = d.exercise(route.exerciseId) ?: return
    val draft = remember {
        mutableStateMapOf<String, Int>().also { m -> m.putAll(route.draft ?: ex.strain) }.also { route.draft = it }
    }
    var unilateral by remember { mutableStateOf(route.unilateral ?: ex.unilateral) }
    var selected by remember { mutableStateOf<String?>(null) }
    var deep by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()
    val group = route.group
    val total = draft.values.sum()
    val colors = draft.filterValues { it > 0 }.mapValues { (_, v) ->
        BodyRenderer.lerpColor(p.raw.blue.toInt(), p.raw.purple.toInt(), (v / 100f).coerceIn(0f, 1f))
    }
    Screen("Muscles: ${ex.name}", onBack = { app.nav.pop() }) {
        Box(Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(20.dp))) {
            Body3D(
                props = bodyProps(p, d).copy(colors = colors, focusGroup = group, selected = selected, dimOthers = true, deep = deep),
                modifier = Modifier.fillMaxWidth().height(340.dp),
                pickFilter = { group == null || it.group == group },
            ) { id ->
                val m = id?.let { MuscleCatalog.get(it) } ?: return@Body3D
                if (group == null) route.group = m.group else selected = m.id
            }
            DeepToggle(deep, Modifier.align(Alignment.TopEnd).padding(10.dp)) { deep = it }
            Dim(if (group == null) "Tap a muscle group to edit it" else "Tap a muscle, then set its share",
                Modifier.align(Alignment.BottomCenter).padding(10.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Unilateral", color = p.text, style = MaterialTheme.typography.titleMedium)
                Dim("Done one side at a time; each side is run separately in play mode")
            }
            Switch(unilateral, { unilateral = it; route.unilateral = it; haptic(false) },
                colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
        }
        Text("Total share: $total %", color = if (total in 90..110) p.ok else p.warn, fontWeight = FontWeight.Bold)
        Dim("Shares are the part of the exercise's strain each muscle takes. Aim for about 100 % in total.")
        if (group == null) {
            SectionTitle("Muscle groups")
            MuscleGroup.entries.forEach { g ->
                val sum = MuscleCatalog.inGroup(g).sumOf { draft[it.id] ?: 0 }
                CardBox(Modifier.fillMaxWidth(), onClick = { route.group = g }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.label, color = p.text, modifier = Modifier.weight(1f))
                        Text(if (sum > 0) "$sum %" else "—", color = if (sum > 0) p.accent2 else p.textDim, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            SectionTitle(group.label)
            MuscleCatalog.inGroup(group).forEach { m ->
                val v = draft[m.id] ?: 0
                CardBox(Modifier.fillMaxWidth(), border = if (selected == m.id) p.accent else null, onClick = { selected = m.id }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(m.name + if (m.deep) " (deep)" else "", color = p.text, modifier = Modifier.weight(1f))
                        Text("$v %", color = if (v > 0) p.accent2 else p.textDim, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = v.toFloat(), valueRange = 0f..100f, steps = 19,
                        onValueChange = { nv ->
                            val r = (Math.round(nv / 5f) * 5)
                            if (r != v) haptic(false)
                            if (r == 0) draft.remove(m.id) else draft[m.id] = r
                            selected = m.id
                        },
                        colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent),
                    )
                }
            }
            PrimaryButton("Done with this muscle group", Modifier.fillMaxWidth(), color = p.accent2) { route.group = null; selected = null }
        }
        PrimaryButton("Save muscles", Modifier.fillMaxWidth()) {
            val shares = draft.filterValues { it > 0 }.toMap()
            app.repo.upsertExercise(ex.copy(strain = shares, unilateral = unilateral))
            haptic(true)
            val top = shares.maxByOrNull { it.value }
            if (top == null) app.notify("Saved without muscles: this exercise won't count toward any muscle", NoticeKind.WARN)
            else app.notify("Saved ${shares.size} muscle${if (shares.size == 1) "" else "s"} · mostly ${MuscleCatalog.name(top.key)} (${top.value})" +
                if (unilateral) " · one side at a time" else "")
            if (route.afterCreate) app.nav.replace(Route.ExerciseDetail(ex.id)) else app.nav.pop()
        }
    }
}

@Composable
fun ExerciseImportScreen() {
    val app = LocalApp.current
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val d = appData()
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showPrompt by remember { mutableStateOf(false) }
    val prompt = remember(d.exercises) { Transfer.exercisePrompt(d.exercises) }
    Screen("Import exercise", onBack = { app.nav.pop() }) {
        Dim("Paste exercise JSON (one object or an array). Muscles are referenced by catalog id.")
        SecondaryButton("Paste from clipboard", Modifier.fillMaxWidth()) {
            val c = readClipboard(ctx)
            if (c.isNullOrBlank()) app.notify("The clipboard is empty: copy the AI's answer first", NoticeKind.WARN) else text = c
        }
        Field("Exercise JSON", text, { text = it; error = null }, singleLine = false, minLines = 6, error = error)
        PrimaryButton("Import", Modifier.fillMaxWidth(), enabled = text.isNotBlank()) {
            try {
                val list = Transfer.parseExercises(text)
                val names = d.exercises.map { it.name }.toMutableList()
                list.forEach { e ->
                    nameError(e.name, names)?.let { throw Transfer.ImportError("\"${e.name}\": $it") }
                    names += e.name
                }
                list.forEach { app.repo.upsertExercise(it) }
                app.notify("Imported ${list.size} exercise${if (list.size == 1) "" else "s"}")
                app.nav.pop()
            } catch (e: Transfer.ImportError) { error = e.message } catch (e: Exception) { error = "Couldn't import: ${e.message}" }
        }
        SectionTitle("Ask an AI to write it")
        CardBox(Modifier.fillMaxWidth()) {
            Dim("This prompt contains the app's full muscle catalog. Paste it into any chat AI, describe the exercise, and paste its answer above.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Copy prompt", Modifier.weight(1f)) { copyToClipboard(ctx, "Prompt", prompt) }
                SecondaryButton("Share prompt", Modifier.weight(1f)) { shareText(ctx, "Exercise prompt", prompt) }
            }
            Chip(if (showPrompt) "Hide prompt" else "Show prompt", onClick = { showPrompt = !showPrompt })
            if (showPrompt) Text(prompt, color = p.textDim, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun ExercisePickerScreen(route: Route.ExercisePicker) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    var q by rememberSaveable { mutableStateOf("") }
    Screen(route.title, onBack = { app.nav.pop() }) {
        Field("Search", q, { q = it })
        val list = d.exercises.filter { q.isBlank() || it.name.contains(q, true) || it.strain.keys.any { m -> MuscleCatalog.name(m).contains(q, true) } }
            .sortedBy { it.name.lowercase() }
        if (list.isEmpty()) Dim("No exercises match. Create one in the Exercises tab.")
        list.forEachIndexed { i, ex ->
            CardBox(Modifier.fillMaxWidth().entrance(i), onClick = { route.onPick(ex); app.nav.pop() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(typeIcon(ex.type), null, tint = p.accent)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ex.name, color = p.text, style = MaterialTheme.typography.titleMedium)
                        Dim(ex.strain.entries.sortedByDescending { it.value }.take(3).joinToString { "${MuscleCatalog.name(it.key)} ${it.value}%" })
                    }
                }
            }
        }
    }
}

