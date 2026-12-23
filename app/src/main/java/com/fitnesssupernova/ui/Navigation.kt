package com.fitnesssupernova.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import com.fitnesssupernova.data.Exercise
import com.fitnesssupernova.data.MuscleGroup
import com.fitnesssupernova.data.Repository
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.data.Session

enum class Tab(val label: String, val icon: ImageVector) {
    PROGRESS("Progress", Icons.Filled.Insights),
    START("Start", Icons.Filled.PlayArrow),
    EXERCISES("Exercises", Icons.Filled.FitnessCenter),
    SETTINGS("Settings", Icons.Filled.Settings),
}

private var routeCounter = 0L

/** Screens. Each pushed instance carries its own UI state so it survives sub-navigation. */
sealed class Route {
    val key: Long = ++routeCounter
    open val fullScreen: Boolean get() = false

    class Home(val tab: Tab) : Route()
    class MuscleDetail(val muscleId: String) : Route()
    class ExerciseDetail(val exerciseId: String) : Route()
    class ExerciseInfo(val exerciseId: String?) : Route()
    class ExerciseMuscles(val exerciseId: String, val afterCreate: Boolean = false) : Route() {
        var draft: MutableMap<String, Int>? = null
        var unilateral: Boolean? = null
        var group by mutableStateOf<MuscleGroup?>(null)
    }
    class ExerciseImport : Route()
    class ExerciseMovement(val exerciseId: String) : Route() {
        val keys: SnapshotStateList<Map<String, Map<String, Float>>> = mutableStateListOf()
        var loaded = false
        var seconds by mutableFloatStateOf(2.4f)
        /** everything but the poses: support, equipment, timing (one entry per pose), view, preset name */
        var meta by mutableStateOf(com.fitnesssupernova.data.Movement())
        var sel by mutableIntStateOf(0)
        var joint by mutableStateOf("shoulder")
        var side by mutableStateOf("")
        var playing by mutableStateOf(false)
        // "ask an AI" box
        var showPrompt by mutableStateOf(false)
        var aiText by mutableStateOf("")
        var aiError by mutableStateOf<String?>(null)
        var aiNotes by mutableStateOf<List<String>>(emptyList())
    }
    class RoutineInfo(val routineId: String?, val thenEditItems: Boolean = false) : Route()
    class RoutineEdit(val routineId: String) : Route() {
        val items: SnapshotStateList<RoutineItem> = mutableStateListOf()
        var loaded = false
    }
    class RoutineImport : Route()
    class Advice(val routineId: String, val startAfter: Boolean) : Route()
    class Play : Route() { override val fullScreen get() = true }
    class Summary(val draft: Session) : Route() {
        override val fullScreen get() = true
        var step by mutableStateOf(0)
        var failureIndex by mutableStateOf(0)
        val yes = mutableStateMapOf<String, Boolean>()
        var committed by mutableStateOf<com.fitnesssupernova.engine.Engine.CommitResult?>(null)
    }
    class WeeklyPlan : Route()
    class Injuries : Route()
    class EquipmentList : Route()
    /** [id] null = a new piece of [kind] */
    class EquipmentEdit(val id: String?, val kind: String) : Route() {
        var draft by mutableStateOf<com.fitnesssupernova.data.Equipment?>(null)
    }
    class Today : Route()
    /** the user's own avatar, shaped in the 3D body's editor */
    class Avatar : Route() { override val fullScreen get() = true }
    class ExercisePicker(val title: String = "Pick an exercise", val onPick: (Exercise) -> Unit) : Route()
}

class Navigator {
    var tab by mutableStateOf(Tab.PROGRESS)
        private set
    private val stacks: Map<Tab, SnapshotStateList<Route>> = Tab.entries.associateWith { mutableStateListOf<Route>(Route.Home(it)) }
    /** +1 push, -1 pop, 0 tab switch: used for transition direction */
    var direction by mutableStateOf(0)
        private set

    val stack: List<Route> get() = stacks.getValue(tab)
    val current: Route get() = stack.last()
    val canPop: Boolean get() = stack.size > 1

    fun switchTab(t: Tab) {
        if (t == tab) {
            // tapping the active tab returns to its root
            val s = stacks.getValue(t)
            if (s.size > 1) { direction = -1; while (s.size > 1) s.removeAt(s.lastIndex) }
            return
        }
        direction = 0
        tab = t
    }

    fun push(r: Route) { direction = 1; stacks.getValue(tab).add(r) }

    fun pop(): Boolean {
        val s = stacks.getValue(tab)
        if (s.size <= 1) return false
        direction = -1
        s.removeAt(s.lastIndex)
        return true
    }

    /** Replaces the top screen (e.g. Info → Muscles after creating an exercise). */
    fun replace(r: Route) {
        val s = stacks.getValue(tab)
        direction = 1
        s[s.lastIndex] = r
    }

    fun popTo(predicate: (Route) -> Boolean) {
        val s = stacks.getValue(tab)
        direction = -1
        while (s.size > 1 && !predicate(s.last())) s.removeAt(s.lastIndex)
    }

    fun resetTo(t: Tab) {
        val s = stacks.getValue(t)
        while (s.size > 1) s.removeAt(s.lastIndex)
        direction = 0
        tab = t
    }
}

class AppState(val repo: Repository) {
    val nav = Navigator()
    val notices = Notices()
    var workout by mutableStateOf<Workout?>(null)
}

val LocalApp = staticCompositionLocalOf<AppState> { error("AppState not provided") }
