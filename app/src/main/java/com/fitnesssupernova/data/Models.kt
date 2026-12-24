package com.fitnesssupernova.data

import kotlinx.serialization.Serializable

@Serializable
enum class ExType {
    WEIGHTS, CARDIO,
    /** light preparation before the work sets: logged like weights, barely adds to strain and no progression */
    WARMUP,
    /** held stretches, usually after the work: each set's "reps" are the seconds held */
    STRETCH;

    val label: String get() = when (this) { WEIGHTS -> "Weights"; CARDIO -> "Cardio"; WARMUP -> "Warm-up"; STRETCH -> "Stretch" }
    val plural: String get() = when (this) { WARMUP -> "Warm-ups"; STRETCH -> "Stretches"; else -> label }
    /** prepares or loosens rather than trains: hardly any strain, no work sets, no progression */
    val light: Boolean get() = this == WARMUP || this == STRETCH
    /** sets are held for a time: their reps are seconds */
    val timed: Boolean get() = this == STRETCH

    companion object {
        /** from an imported "type": "Cardio", "Warm-up" (also "warmup", "warm up"), "Stretch", anything else is Weights */
        fun parse(s: String?): ExType = s?.lowercase()?.filter { it.isLetter() }.let {
            when { it == null -> WEIGHTS; it.startsWith("c") -> CARDIO; it.startsWith("warm") -> WARMUP; it.startsWith("stretch") -> STRETCH; else -> WEIGHTS }
        }
    }
}

@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val desc: String = "",
    val image: String? = null,
    val type: ExType = ExType.WEIGHTS,
    /** muscle id -> share of strain, 0..100 */
    val strain: Map<String, Int> = emptyMap(),
    val unilateral: Boolean = false,
    /** how the exercise moves, shown on the 3D body (baked once per change, see anim/Motion.kt) */
    val movement: Movement? = null,
)

/**
 * An exercise movement: poses the body loops through, eased from one to the next.
 * Each pose maps a joint ("elbow" = both sides) or one side ("elbowL", "elbowR") to axis → degrees,
 * using the joints and ranges of anim/Skeleton.kt. The extra key "body" tilts the whole body
 * (x: lean forward, 90 = face down, -90 = on the back; z: roll onto a side).
 */
@Serializable
data class Movement(
    val keys: List<Map<String, Map<String, Float>>> = emptyList(),
    /** one full loop when [moves] is empty (split evenly between the poses) */
    val seconds: Float = 2.4f,
    /** what holds the body up: [SUPPORT_FEET], [SUPPORT_BENCH], [SUPPORT_SEAT], [SUPPORT_FLOOR], [SUPPORT_KNEES], [SUPPORT_HANG], [SUPPORT_DIP] or [SUPPORT_UPPER_BACK] */
    val support: String = SUPPORT_FEET,
    /** equipment drawn with the body, see anim/Props.kt (barbell, dumbbells, bench, bar, cable_low, cable_high, ...) */
    val props: List<String> = emptyList(),
    /** seconds of pause at each pose */
    val holds: List<Float> = emptyList(),
    /** seconds from each pose to the next (lifting fast, lowering slowly); empty = [seconds] split evenly */
    val moves: List<Float> = emptyList(),
    /** best camera angle around the body in radians (0 = front, 1.57 = from the figure's left); null = three-quarter */
    val viewYaw: Float? = null,
    /** the ready-made movement this is (kept up to date with the app); null once edited */
    val preset: String? = null,
    /** prop → id of the user's own piece of equipment it uses ([AppData.equipment]); missing = the generic one */
    val gear: Map<String, String> = emptyMap(),
) {
    /** seconds of the move out of pose [i] */
    fun moveTime(i: Int): Float = moves.getOrNull(i) ?: (seconds / keys.size.coerceAtLeast(1))
    fun holdTime(i: Int): Float = holds.getOrNull(i) ?: 0f
    val loopSeconds: Float get() = if (keys.size <= 1) seconds else keys.indices.sumOf { (moveTime(it) + holdTime(it)).toDouble() }.toFloat()
}

const val SUPPORT_FEET = "feet"
const val SUPPORT_BENCH = "bench"
const val SUPPORT_SEAT = "seat"
const val SUPPORT_FLOOR = "floor"
const val SUPPORT_HANG = "hang"
/** kneeling: the shins lie on the floor and stay there; bending the hips brings the trunk down (cable crunch) */
const val SUPPORT_KNEES = "knees"
/** hands on two parallel bars at the sides, arms holding the body up (dips) */
const val SUPPORT_DIP = "dip"
/** upper back on the edge of a bench, feet flat on the floor (hip thrust) */
const val SUPPORT_UPPER_BACK = "upper_back"

@Serializable
data class SetPlan(val reps: Int = 10, val weight: Double = 0.0)

@Serializable
data class RoutineItem(
    val exerciseId: String,
    val sets: List<SetPlan> = listOf(SetPlan()),
    val minutes: Double = 20.0,
    /** mean intensity 1..10 */
    val intensity: Double = 5.0,
    /** optional speed; when set it is shown instead of intensity */
    val kmh: Double? = null,
)

@Serializable
data class Routine(
    val id: String,
    val title: String,
    val desc: String = "",
    val image: String? = null,
    val items: List<RoutineItem> = emptyList(),
)

@Serializable
data class DoneSet(
    val reps: Int,
    val weight: Double,
    /** "L", "R" or null for bilateral */
    val side: String? = null,
)

@Serializable
data class Entry(
    val exerciseId: String,
    val planned: RoutineItem,
    val sets: List<DoneSet> = emptyList(),
    val minutes: Double = 0.0,
    val intensity: Double = 0.0,
    val kmh: Double? = null,
)

@Serializable
data class Session(
    val id: String,
    val routineId: String? = null,
    val routineTitle: String = "",
    val start: Long,
    val end: Long,
    val entries: List<Entry> = emptyList(),
    /** muscle id -> absolute strain */
    val strain: Map<String, Double> = emptyMap(),
    /** muscle id -> ratio of strain to the muscle's ideal strain */
    val load: Map<String, Double> = emptyMap(),
    /** muscle id -> effective sets */
    val effSets: Map<String, Double> = emptyMap(),
)

@Serializable
data class MuscleRecord(
    /** ideal strain (100%) */
    val baseline: Double = 0.0,
    /** user confirmed failure at least once */
    val confirmed: Boolean = false,
    /** recovery: not to be loaded hard before this time */
    val restUntil: Long = 0,
    /** moment of the last overload (0 = never) */
    val overloadAt: Long = 0,
    val lastTrained: Long = 0,
    val lastRatio: Double = 0.0,
)

@Serializable
enum class Severity(val label: String, val factor: Double) {
    OK("OK", 1.0), MILD("Mild", 0.9), MODERATE("Moderate", 0.7), SEVERE("Severe", 0.5);

    fun next(): Severity = entries[(ordinal + 1) % entries.size]
}

@Serializable
data class Stat(val date: Long, val weight: Double, val height: Double)

@Serializable
data class AppColors(
    val background: Long = 0xFF0D0F14,
    val grey: Long = 0xFF6B7280,
    val red: Long = 0xFFEF4444,
    val yellow: Long = 0xFFFACC15,
    val green: Long = 0xFF22C55E,
    val blue: Long = 0xFF3B82F6,
    val purple: Long = 0xFFA855F7,
    val graph1: Long = 0xFF40C4FF,
    val graph2: Long = 0xFFFF6E40,
)

@Serializable
data class Prefs(
    val dominantRight: Boolean = true,
    /** weight step of exercises without weight-holding equipment (body weight, no movement) */
    val weightStep: Double = 2.5,
    /** equipment kind → its weight step when the exercise uses no piece of the user's own with a step ([Gear.weightStep]) */
    val gearSteps: Map<String, Double> = emptyMap(),
    val restTimer: Boolean = true,
    /** work out muscle strain from the exercise's movement and the weight (engine/MovementStrain.kt) */
    val movementStrain: Boolean = true,
    /** 3D body: every muscle in its own anatomy colour ([com.fitnesssupernova.data.Muscle.color]) instead of status colours */
    val anatomyColors: Boolean = false,
    val colors: AppColors = AppColors(),
    /** the user's own avatar (build and look), as the 3D body's editor keeps it (JSON); null = the standard body */
    val avatar: String? = null,
    /** draw the 3D body with the app's own OpenGL ES renderer (avatar/AvatarEngine.kt) instead of the WebView (beta) */
    val nativeAvatar: Boolean = false,
)

const val PLAN_REST = "REST"

/** 2: starter exercises got the reworked movements (body positions, equipment, tempo); 3: 18 more starter exercises; 4: warm-ups for each muscle group; 5: stretches; 6: new starter routines (arms, back, legs, grip, abs) replace all routines */
const val DATA_VERSION = 6

@Serializable
data class AppData(
    val version: Int = DATA_VERSION,
    val exercises: List<Exercise> = emptyList(),
    val routines: List<Routine> = emptyList(),
    val sessions: List<Session> = emptyList(),
    val muscles: Map<String, MuscleRecord> = emptyMap(),
    val injuries: Map<String, Severity> = emptyMap(),
    val stats: List<Stat> = emptyList(),
    val prefs: Prefs = Prefs(),
    /** 7 entries Monday..Sunday: null = empty, PLAN_REST, or a routine id */
    val weekPlan: List<String?> = List(7) { null },
    /** the user's own equipment, each set up its own way (data/Equipment.kt) */
    val equipment: List<Equipment> = emptyList(),
) {
    fun exercise(id: String) = exercises.firstOrNull { it.id == id }
    fun routine(id: String) = routines.firstOrNull { it.id == id }
    fun injury(muscleId: String) = injuries[muscleId] ?: Severity.OK
    fun rig(ex: Exercise?) = Gear.rig(ex?.movement, equipment)
    /** how much this exercise's weight goes up or down (its equipment's step) */
    fun weightStep(ex: Exercise?) = Gear.weightStep(ex?.movement, equipment, prefs)
    val bodyMass: Double get() = stats.maxByOrNull { it.date }?.weight ?: 75.0
}
