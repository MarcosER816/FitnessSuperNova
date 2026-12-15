package com.fitnesssupernova.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
    isLenient = true
}

fun newId(): String = UUID.randomUUID().toString()

/** Keeps every piece of app data in one JSON file in internal storage. */
class Repository(private val context: Context) {
    private val file = File(context.filesDir, "fitnesssupernova.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null

    private val _data = MutableStateFlow(load())
    val data: StateFlow<AppData> = _data
    val value: AppData get() = _data.value

    init {
        // analyse the exercises' movements for the strain model once, off the main thread
        scope.launch(Dispatchers.Default) {
            val d = _data.value
            d.exercises.forEach { e -> e.movement?.let { runCatching { com.fitnesssupernova.engine.MovementStrain.profile(it, d.rig(e)) } } }
        }
    }

    private fun load(): AppData = try {
        if (file.exists()) AppJson.decodeFromString(AppData.serializer(), file.readText()).normalized().let(Migration::migrate).let { Seed.replaceRoutines(it, it.version) }.let { it.copy(exercises = Seed.withMovements(Seed.withNewStarters(it.exercises, it.version), it.version), version = DATA_VERSION) }
        else Seed.initial()
    } catch (e: Exception) {
        // keep a copy of the unreadable file rather than silently losing it
        runCatching { file.copyTo(File(context.filesDir, "fitnesssupernova.broken.json"), overwrite = true) }
        Seed.initial()
    }

    private fun AppData.normalized(): AppData =
        if (weekPlan.size == 7) this else copy(weekPlan = (weekPlan + List(7) { null }).take(7))

    fun update(transform: (AppData) -> AppData) {
        synchronized(this) { _data.value = transform(_data.value) }
        scheduleSave()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(250)
            saveNow()
        }
    }

    fun saveNow() {
        val text = AppJson.encodeToString(AppData.serializer(), _data.value)
        synchronized(file) {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.writeText(text); tmp.delete()
            }
        }
    }

    // ---- convenience mutations ----
    fun upsertExercise(e: Exercise) = update { d ->
        val list = if (d.exercises.any { it.id == e.id }) d.exercises.map { if (it.id == e.id) e else it } else d.exercises + e
        d.copy(exercises = list)
    }

    fun deleteExercise(id: String) = update { d ->
        d.copy(
            exercises = d.exercises.filterNot { it.id == id },
            routines = d.routines.map { r -> r.copy(items = r.items.filterNot { it.exerciseId == id }) },
        )
    }

    fun upsertRoutine(r: Routine) = update { d ->
        val list = if (d.routines.any { it.id == r.id }) d.routines.map { if (it.id == r.id) r else it } else d.routines + r
        d.copy(routines = list)
    }

    fun deleteRoutine(id: String) = update { d ->
        d.copy(routines = d.routines.filterNot { it.id == id }, weekPlan = d.weekPlan.map { if (it == id) null else it })
    }

    fun setPrefs(p: Prefs) = update { it.copy(prefs = p) }

    fun upsertEquipment(e: Equipment) = update { d ->
        d.copy(equipment = if (d.equipment.any { it.id == e.id }) d.equipment.map { if (it.id == e.id) e else it } else d.equipment + e)
    }

    /** removes a piece of equipment; movements that used it fall back to the generic one */
    fun deleteEquipment(id: String) = update { d ->
        d.copy(
            equipment = d.equipment.filter { it.id != id },
            exercises = d.exercises.map { ex ->
                val m = ex.movement
                if (m == null || id !in m.gear.values) ex else ex.copy(movement = m.copy(gear = m.gear.filterValues { it != id }))
            },
        )
    }
}
