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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fitnesssupernova.data.Gear
import com.fitnesssupernova.data.ExType
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.Routine
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.data.SetPlan
import com.fitnesssupernova.data.Transfer
import com.fitnesssupernova.data.newId
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.Warmups
import com.fitnesssupernova.engine.Planner
import com.fitnesssupernova.engine.fmt1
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
import com.fitnesssupernova.ui.components.Disclosure
import com.fitnesssupernova.ui.components.Field
import com.fitnesssupernova.ui.components.Grid
import com.fitnesssupernova.ui.components.LocalImage
import com.fitnesssupernova.ui.components.MiniStepper
import com.fitnesssupernova.ui.components.PrimaryButton
import com.fitnesssupernova.ui.components.Screen
import com.fitnesssupernova.ui.components.SecondaryButton
import com.fitnesssupernova.ui.components.SectionTitle
import com.fitnesssupernova.ui.components.entrance
import com.fitnesssupernova.ui.components.pressable
import com.fitnesssupernova.ui.components.rememberHaptic
import com.fitnesssupernova.util.copyToClipboard
import com.fitnesssupernova.util.importImage
import com.fitnesssupernova.util.nameError
import com.fitnesssupernova.util.readClipboard
import com.fitnesssupernova.util.shareText
import com.fitnesssupernova.util.toast

@Composable
fun StartHome() {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val start = rememberStarter()
    var deleting by remember { mutableStateOf<Routine?>(null) }
    Screen("Start", actions = { Chip("Import JSON", onClick = { app.nav.push(Route.RoutineImport()) }) }) {
        if (app.workout != null) {
            PrimaryButton("Resume workout: ${app.workout!!.routine.title}", Modifier.fillMaxWidth(), color = p.accent2) { app.nav.push(Route.Play()) }
        }
        Dim("Tap a routine to start it. The ⋮ menu edits it.")
        val tiles: List<Routine?> = listOf<Routine?>(null) + d.routines
        Grid(tiles) { i, r ->
            if (r == null) {
                Column(
                    Modifier.fillMaxWidth().aspectRatio(0.85f).entrance(0).clip(RoundedCornerShape(18.dp))
                        .border(1.5.dp, p.accent.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                        .pressable { app.nav.push(Route.RoutineInfo(null, thenEditItems = true)) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Filled.Add, null, tint = p.accent, modifier = Modifier.size(36.dp))
                    Text("Create new routine", color = p.text, style = MaterialTheme.typography.labelLarge)
                }
            } else RoutineTile(r, Modifier.entrance(i), onStart = { start(r.id) }, onDelete = { deleting = r })
        }
    }
    deleting?.let { r ->
        ConfirmDialog("Delete \"${r.title}\"?", "The routine is removed from your weekly plan too. Session history is kept.",
            onConfirm = { app.undoable("Deleted \"${r.title}\"") { app.repo.deleteRoutine(r.id) }; deleting = null }, onDismiss = { deleting = null })
    }
}

@Composable
private fun RoutineTile(r: Routine, modifier: Modifier, onStart: () -> Unit, onDelete: () -> Unit) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    var menu by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth().aspectRatio(0.85f).clip(RoundedCornerShape(18.dp)).background(p.surface)
            .border(1.dp, p.outline, RoundedCornerShape(18.dp)).pressable(onClick = onStart),
    ) {
        Box(Modifier.fillMaxWidth().weight(1f).background(p.surfaceHigh)) {
            LocalImage(r.image, Modifier.fillMaxSize()) {
                Icon(Icons.Filled.PlayArrow, null, tint = p.accent.copy(alpha = 0.8f), modifier = Modifier.size(44.dp))
            }
            Box(Modifier.align(Alignment.TopEnd)) {
                Box(Modifier.padding(4.dp).clip(RoundedCornerShape(50)).background(p.background.copy(alpha = 0.6f)).pressable { menu = true }.padding(6.dp)) {
                    Icon(Icons.Filled.MoreVert, "Routine menu", tint = p.text)
                }
                DropdownMenu(menu, { menu = false }, containerColor = p.surfaceHigh) {
                    DropdownMenuItem(text = { Text("Adapt exercises") }, onClick = { menu = false; app.nav.push(Route.Advice(r.id, startAfter = false)) })
                    DropdownMenuItem(text = { Text("Add or remove exercises") }, onClick = { menu = false; app.nav.push(Route.RoutineEdit(r.id)) })
                    DropdownMenuItem(text = { Text("Change appearance") }, onClick = { menu = false; app.nav.push(Route.RoutineInfo(r.id)) })
                    DropdownMenuItem(text = { Text("Delete", color = p.danger) }, onClick = { menu = false; onDelete() })
                }
            }
        }
        Column(Modifier.padding(10.dp)) {
            Text(r.title, color = p.text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Dim("${r.items.size} exercises · ~${Planner.estimatedMinutes(d, r)} min")
        }
    }
}

@Composable
fun RoutineInfoScreen(route: Route.RoutineInfo) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val d = appData()
    val existing = route.routineId?.let { d.routine(it) }
    var title by rememberSaveable { mutableStateOf(existing?.title ?: "") }
    var desc by rememberSaveable { mutableStateOf(existing?.desc ?: "") }
    var image by rememberSaveable { mutableStateOf(existing?.image) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importImage(ctx, uri)?.let { image = it } ?: app.notify("Couldn't read that image", NoticeKind.ERROR)
    }
    val err = nameError(title, d.routines.filter { it.id != route.routineId }.map { it.title })
    Screen(if (existing == null) "New routine" else "Change appearance", onBack = { app.nav.pop() }) {
        Field("Title", title, { title = it }, error = if (tried || title.isNotEmpty()) err else null)
        Field("Description", desc, { desc = it }, singleLine = false, minLines = 3)
        SectionTitle("Image (optional)")
        Box(
            Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(18.dp)).background(p.surface)
                .border(1.dp, p.outline, RoundedCornerShape(18.dp))
                .pressable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            contentAlignment = Alignment.Center,
        ) { LocalImage(image, Modifier.fillMaxSize()) { Dim("Tap to pick an image") } }
        if (image != null) SecondaryButton("Remove image", Modifier.fillMaxWidth()) { image = null }
        PrimaryButton(if (existing == null) "Next: exercises" else "Save", Modifier.fillMaxWidth()) {
            tried = true
            if (err != null) return@PrimaryButton
            if (existing == null) {
                val r = Routine(id = newId(), title = title.trim(), desc = desc.trim(), image = image)
                app.repo.upsertRoutine(r)
                app.notify("Created \"${r.title}\"" + if (route.thenEditItems) ": now add its exercises" else "")
                if (route.thenEditItems) app.nav.replace(Route.RoutineEdit(r.id)) else app.nav.pop()
            } else {
                app.repo.upsertRoutine(existing.copy(title = title.trim(), desc = desc.trim(), image = image))
                app.notify("Saved \"${title.trim()}\"")
                app.nav.pop()
            }
        }
    }
}

fun defaultItem(d: com.fitnesssupernova.data.AppData, ex: Exercise): RoutineItem {
    val last = Engine.lastEntry(d, ex.id)?.second
    return if (ex.type == ExType.CARDIO) RoutineItem(ex.id, sets = emptyList(), minutes = last?.minutes?.takeIf { it > 0 } ?: 20.0,
        intensity = last?.intensity?.takeIf { it > 0 } ?: 5.0, kmh = last?.kmh)
    else {
        val w = last?.sets?.maxOfOrNull { it.weight } ?: 0.0
        val reps = last?.sets?.firstOrNull()?.reps ?: 10
        if (ex.type.light) Warmups.item(ex) else RoutineItem(ex.id, sets = List(3) { SetPlan(reps, w) })
    }
}

@Composable
fun RoutineEditScreen(route: Route.RoutineEdit) {
    val app = LocalApp.current
    val p = LocalPalette.current
    val d = appData()
    val r = d.routine(route.routineId)
    val haptic = rememberHaptic()
    val start = rememberStarter()
    if (r == null) { Screen("Routine", onBack = { app.nav.pop() }) { Dim("This routine was deleted.") }; return }
    remember(route.key) {
        if (!route.loaded) { route.items.clear(); route.items.addAll(r.items); route.loaded = true }
        0
    }
    val items = route.items
    fun save() {
        app.repo.upsertRoutine(r.copy(items = items.toList()))
        val sets = items.sumOf { it2 -> if (d.exercise(it2.exerciseId)?.type.let { t -> t == null || t == ExType.CARDIO || t.light }) 0 else it2.sets.size }
        app.notify("Saved \"${r.title}\": ${items.size} exercise${if (items.size == 1) "" else "s"}" + if (sets > 0) ", $sets sets" else "")
    }
    Screen(r.title, onBack = { app.nav.pop() }) {
        Dim("Lifts: 1–5 sets of reps × weight (0 kg = bodyweight). Cardio: minutes and mean intensity (1–10) or km/h. Warm-ups go first: easy sets that prepare the muscles. Stretches go last: holds in seconds.")
        items.forEachIndexed { idx, item ->
            val ex = d.exercise(item.exerciseId) ?: return@forEachIndexed
            CardBox(Modifier.fillMaxWidth().entrance(idx)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${idx + 1}. ${ex.name}", color = p.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconBtn(Icons.Filled.KeyboardArrowUp, "Move up", idx > 0) { items.add(idx - 1, items.removeAt(idx)) }
                    IconBtn(Icons.Filled.KeyboardArrowDown, "Move down", idx < items.lastIndex) { items.add(idx + 1, items.removeAt(idx)) }
                    IconBtn(Icons.Filled.Close, "Remove", true) {
                        val removed = items.removeAt(idx)
                        app.notices.show("Removed ${ex.name}", NoticeKind.DELETED, "Undo") { items.add(idx.coerceAtMost(items.size), removed) }
                    }
                }
                if (ex.type == ExType.CARDIO) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Minutes", color = p.textDim, modifier = Modifier.weight(1f))
                        MiniStepper(fmt1(item.minutes), { items[idx] = item.copy(minutes = (item.minutes + 1).coerceAtMost(600.0)) },
                            { items[idx] = item.copy(minutes = (item.minutes - 1).coerceAtLeast(1.0)) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Mean intensity (1–10)", color = p.textDim, modifier = Modifier.weight(1f))
                        MiniStepper(fmt1(item.intensity), { items[idx] = item.copy(intensity = (item.intensity + 0.5).coerceAtMost(10.0)) },
                            { items[idx] = item.copy(intensity = (item.intensity - 0.5).coerceAtLeast(1.0)) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Speed", color = p.textDim, modifier = Modifier.weight(1f))
                        if (item.kmh == null) Chip("Add km/h", onClick = { items[idx] = item.copy(kmh = 8.0) })
                        else {
                            MiniStepper(fmt1(item.kmh), { items[idx] = item.copy(kmh = (item.kmh + 0.5).coerceAtMost(60.0)) },
                                { items[idx] = item.copy(kmh = (item.kmh - 0.5).coerceAtLeast(0.5)) }, suffix = " km/h")
                            IconBtn(Icons.Filled.Close, "Remove speed", true) { items[idx] = item.copy(kmh = null) }
                        }
                    }
                } else {
                    val step = d.weightStep(ex)
                    // stretches: seconds held, in steps of 5, no weight
                    val timed = ex.type.timed
                    val rStep = if (timed) 5 else 1; val rMax = if (timed) 180 else 100
                    item.sets.forEachIndexed { si, s ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Set ${si + 1}", color = p.textDim, modifier = Modifier.width(44.dp), style = MaterialTheme.typography.bodySmall)
                            MiniStepper("${s.reps}", { items[idx] = item.copy(sets = item.sets.mapIndexed { k, x -> if (k == si) x.copy(reps = (x.reps + rStep).coerceAtMost(rMax)) else x }) },
                                { items[idx] = item.copy(sets = item.sets.mapIndexed { k, x -> if (k == si) x.copy(reps = (x.reps - rStep).coerceAtLeast(rStep)) else x }) }, suffix = if (timed) " s" else " r",
                                modifier = if (timed) Modifier.weight(1f) else Modifier)
                            if (!timed) MiniStepper(if (s.weight <= 0) "BW" else fmt1(s.weight),
                                { items[idx] = item.copy(sets = item.sets.mapIndexed { k, x -> if (k == si) x.copy(weight = Gear.stepUp(x.weight, step)) else x }) },
                                { items[idx] = item.copy(sets = item.sets.mapIndexed { k, x -> if (k == si) x.copy(weight = Gear.stepDown(x.weight, step)) else x }) },
                                Modifier.weight(1f))
                            if (item.sets.size > 1) IconBtn(Icons.Filled.Close, "Remove set", true) {
                                items[idx] = item.copy(sets = item.sets.filterIndexed { k, _ -> k != si })
                            }
                        }
                    }
                    if (item.sets.size < 5) Chip("+ Add set", onClick = {
                        items[idx] = item.copy(sets = item.sets + (item.sets.lastOrNull() ?: SetPlan()))
                    })
                }
            }
        }
        SecondaryButton("+ Add exercise", Modifier.fillMaxWidth(), color = p.accent2) {
            app.nav.push(Route.ExercisePicker("Add to ${r.title}") { ex -> items.add(defaultItem(app.repo.value, ex)); app.notify("Added ${ex.name}", NoticeKind.INFO) })
        }
        // warm-ups for the muscle groups this routine works, put first; stretches for them, put last
        val warm = remember(items.toList(), d.exercises) { Warmups.pick(d, items.toList()) }
        val stretches = remember(items.toList(), d.exercises) { Warmups.pick(d, items.toList(), type = ExType.STRETCH) }
        if (warm.isNotEmpty()) SecondaryButton("+ Add warm-ups (${warm.size})", Modifier.fillMaxWidth(), color = p.accent) {
            val at = items.indexOfFirst { d.exercise(it.exerciseId)?.type != ExType.WARMUP }.let { if (it < 0) items.size else it }
            items.addAll(at, warm.map { Warmups.item(it) })
            app.notices.show("Added warm-ups: " + warm.joinToString { it.name }, NoticeKind.INFO, "Undo") {
                warm.forEach { w -> items.indexOfFirst { it.exerciseId == w.id }.takeIf { it >= 0 }?.let { items.removeAt(it) } }
            }
        }
        if (stretches.isNotEmpty()) SecondaryButton("+ Add stretches (${stretches.size})", Modifier.fillMaxWidth(), color = p.accent) {
            items.addAll(stretches.map { Warmups.item(it) })
            app.notices.show("Added stretches: " + stretches.joinToString { it.name }, NoticeKind.INFO, "Undo") {
                stretches.forEach { w -> items.indexOfLast { it.exerciseId == w.id }.takeIf { it >= 0 }?.let { items.removeAt(it) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Save", Modifier.weight(1f)) { save(); haptic(true); app.nav.pop() }
            PrimaryButton("Save and start", Modifier.weight(1f), enabled = items.isNotEmpty()) {
                save(); haptic(true); start(r.id)
            }
        }
    }
}

@Composable
private fun IconBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).pressable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = if (enabled) p.text else p.textDim.copy(alpha = 0.3f), modifier = Modifier.size(20.dp))
    }
}

@Composable
fun RoutineImportScreen() {
    val app = LocalApp.current
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val d = appData()
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showPrompt by remember { mutableStateOf(false) }
    val prompt = remember(d) { Transfer.routinePrompt(d) }
    Screen("Import routine", onBack = { app.nav.pop() }) {
        Dim("Paste routine JSON. Exercises are referenced by name and must exist already.")
        SecondaryButton("Paste from clipboard", Modifier.fillMaxWidth()) {
            val c = readClipboard(ctx)
            if (c.isNullOrBlank()) app.notify("The clipboard is empty: copy the AI's answer first", NoticeKind.WARN) else text = c
        }
        Field("Routine JSON", text, { text = it; error = null }, singleLine = false, minLines = 6, error = error)
        PrimaryButton("Import", Modifier.fillMaxWidth(), enabled = text.isNotBlank()) {
            try {
                val r = Transfer.parseRoutine(d, text)
                nameError(r.title, d.routines.map { it.title })?.let { throw Transfer.ImportError("\"${r.title}\": $it") }
                app.repo.upsertRoutine(r)
                app.notify("Imported \"${r.title}\"")
                app.nav.pop()
            } catch (e: Transfer.ImportError) { error = e.message } catch (e: Exception) { error = "Couldn't import: ${e.message}" }
        }
        SectionTitle("Ask an AI to write it")
        CardBox(Modifier.fillMaxWidth()) {
            Dim("This prompt lists your exercises and your last performance on each. Paste it into any chat AI, describe the routine you want, and paste the answer above.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Copy prompt", Modifier.weight(1f)) { copyToClipboard(ctx, "Prompt", prompt) }
                SecondaryButton("Share prompt", Modifier.weight(1f)) { shareText(ctx, "Routine prompt", prompt) }
            }
            Chip(if (showPrompt) "Hide prompt" else "Show prompt", onClick = { showPrompt = !showPrompt })
            if (showPrompt) Text(prompt, color = p.textDim, style = MaterialTheme.typography.bodySmall)
        }
        if (d.routines.isNotEmpty()) {
            CardBox(Modifier.fillMaxWidth()) { Disclosure("Export a routine", sub = "Copy or share one of yours as JSON") {
                d.routines.forEach { r ->
                    Text(r.title, color = p.text, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton("Copy JSON", Modifier.weight(1f)) { copyToClipboard(ctx, r.title, Transfer.routineToJson(d, r)) }
                        SecondaryButton("Share JSON", Modifier.weight(1f)) {
                            shareText(ctx, r.title, Transfer.routineToJson(d, r), com.fitnesssupernova.util.safeFileName(r.title) + ".json")
                        }
                    }
                }
            } }
        }
    }
}
