package com.fitnesssupernova.anim

import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.data.SUPPORT_BENCH
import com.fitnesssupernova.data.SUPPORT_FEET
import com.fitnesssupernova.data.SUPPORT_FLOOR
import com.fitnesssupernova.data.SUPPORT_HANG
import com.fitnesssupernova.data.SUPPORT_KNEES
import com.fitnesssupernova.data.SUPPORT_SEAT

/**
 * Ready-made movements. Walk, run, cycling and some arm poses come from the reference
 * (tools/muscle_reference.html, MOVES); the rest are made the same way for the common exercises.
 * Angles in degrees on the joints of anim/Skeleton.kt; x = bend / raise forward, z = raise sideways, y = twist.
 * "body" tilts the whole body (x 90 = face down, -90 = on the back).
 * Tempo: [moves] = seconds from each pose to the next (lifting ~1 s, lowering slower), [holds] = pause at each pose.
 */
object Presets {
    private fun j(vararg a: Pair<String, Float>) = mapOf(*a)
    private fun pose(vararg p: Pair<String, Map<String, Float>>) = mapOf(*p)
    private fun mv(
        seconds: Float, vararg keys: Map<String, Map<String, Float>>,
        support: String = SUPPORT_FEET, props: List<String> = emptyList(),
        moves: List<Float> = emptyList(), holds: List<Float> = emptyList(), yaw: Float? = null,
    ) = Movement(keys.toList(), seconds, support, props, holds, moves, yaw)

    private val SIDE = 1.25f
    private val onBack = "body" to j("x" to -90f)
    private val faceDown = "body" to j("x" to 90f)
    /** lying on a bench: feet down on the floor either side */
    private val benchLegs = arrayOf("hip" to j("x" to -12f, "z" to 22f), "knee" to j("x" to 85f))

    val all: Map<String, Movement> = linkedMapOf(
        "Bench press" to mv(2.6f,
            pose(onBack, *benchLegs, "shoulder" to j("x" to 88f, "z" to 12f), "elbow" to j("x" to 4f)),
            pose(onBack, *benchLegs, "shoulder" to j("x" to 18f, "z" to 62f), "elbow" to j("x" to 100f)),
            support = SUPPORT_BENCH, props = listOf("bench", "barbell"), moves = listOf(1.8f, 1f), holds = listOf(.35f, .2f), yaw = .75f),
        "Push-up" to mv(2.4f,
            pose("body" to j("x" to 72f), "shoulder" to j("x" to 45f, "z" to 10f), "elbow" to j("x" to 4f), "ankle" to j("x" to 30f)),
            pose("body" to j("x" to 84f), "shoulder" to j("x" to -10f, "z" to 40f), "elbow" to j("x" to 95f), "ankle" to j("x" to 36f)),
            support = SUPPORT_FLOOR, props = listOf("mat"), moves = listOf(1.5f, .9f), holds = listOf(.3f, .15f), yaw = SIDE),
        "Plank" to mv(2f,
            pose("body" to j("x" to 78f), "shoulder" to j("x" to 55f), "elbow" to j("x" to 90f), "ankle" to j("x" to 32f)),
            support = SUPPORT_FLOOR, props = listOf("mat"), yaw = SIDE),
        "Shoulder press" to mv(2.6f,
            pose("shoulder" to j("x" to 70f, "z" to 30f), "elbow" to j("x" to 125f, "y" to 0f)),
            pose("shoulder" to j("x" to 165f, "z" to 18f), "elbow" to j("x" to 5f, "y" to 0f)),
            props = listOf("barbell"), moves = listOf(1f, 1.6f), holds = listOf(.2f, .3f), yaw = .9f),
        "Biceps curl" to mv(2.4f,
            pose("elbow" to j("x" to 5f)),
            pose("elbow" to j("x" to 135f), "shoulder" to j("x" to 12f), "wrist" to j("x" to 12f)),
            props = listOf("dumbbells"), moves = listOf(1f, 1.8f), holds = listOf(.15f, .4f), yaw = .7f),
        "Cable curl" to mv(2.4f,
            pose("elbow" to j("x" to 5f), "shoulder" to j("x" to 8f)),
            pose("elbow" to j("x" to 135f), "shoulder" to j("x" to 15f), "wrist" to j("x" to 12f)),
            props = listOf("cable_low"), moves = listOf(1f, 1.8f), holds = listOf(.15f, .4f), yaw = 1.1f),
        "Lateral raise" to mv(2.4f,
            pose("shoulder" to j("z" to 8f, "x" to 8f), "elbow" to j("x" to 15f, "y" to 90f)),
            pose("shoulder" to j("z" to 88f, "x" to 8f), "elbow" to j("x" to 15f, "y" to 90f)),
            props = listOf("dumbbells"), moves = listOf(1f, 1.7f), holds = listOf(.1f, .35f), yaw = .3f),
        "Squat" to mv(3f,
            pose("shoulder" to j("z" to 78f, "x" to -25f, "y" to 45f), "elbow" to j("x" to 115f)),
            pose("hip" to j("x" to 100f, "z" to 8f), "knee" to j("x" to 115f), "waist" to j("x" to 28f),
                "shoulder" to j("z" to 78f, "x" to -25f, "y" to 45f), "elbow" to j("x" to 115f)),
            props = listOf("barbell_back"), moves = listOf(1.8f, 1.1f), holds = listOf(.35f, .2f), yaw = SIDE),
        "Deadlift" to mv(3f,
            pose("hip" to j("x" to 85f), "knee" to j("x" to 28f), "waist" to j("x" to 22f), "shoulder" to j("x" to 62f), "elbow" to j("y" to 175f)),
            pose("shoulder" to j("x" to 2f), "elbow" to j("y" to 175f)),
            props = listOf("barbell"), moves = listOf(1.3f, 1.6f), holds = listOf(.3f, .4f), yaw = SIDE),
        "Pull-up" to mv(2.6f,
            pose("shoulder" to j("z" to 165f, "x" to 8f), "elbow" to j("x" to 8f, "y" to 175f), "knee" to j("x" to 35f)),
            pose("shoulder" to j("z" to 45f, "x" to 12f), "elbow" to j("x" to 125f, "y" to 175f), "knee" to j("x" to 35f), "girdle" to j("y" to -12f)),
            support = SUPPORT_HANG, props = listOf("bar"), moves = listOf(1.1f, 1.7f), holds = listOf(.25f, .35f), yaw = .7f),
        "Lat pulldown" to mv(2.6f,
            pose("shoulder" to j("z" to 160f, "x" to 10f), "elbow" to j("x" to 10f, "y" to 175f), "hip" to j("x" to 90f), "knee" to j("x" to 90f), "waist" to j("x" to -8f)),
            pose("shoulder" to j("z" to 40f, "x" to 10f), "elbow" to j("x" to 120f, "y" to 175f), "hip" to j("x" to 90f), "knee" to j("x" to 90f), "waist" to j("x" to -12f),
                "girdle" to j("y" to -12f)),
            support = SUPPORT_SEAT, props = listOf("bench", "cable_high"), moves = listOf(1f, 1.7f), holds = listOf(.2f, .35f), yaw = .8f),
        "Bent-over row" to mv(2.4f,
            pose("hip" to j("x" to 50f), "knee" to j("x" to 25f), "waist" to j("x" to 22f), "shoulder" to j("x" to 72f), "elbow" to j("x" to 5f, "y" to 175f)),
            pose("hip" to j("x" to 50f), "knee" to j("x" to 25f), "waist" to j("x" to 22f), "shoulder" to j("x" to 5f), "elbow" to j("x" to 105f, "y" to 175f), "girdle" to j("y" to -15f)),
            props = listOf("barbell"), moves = listOf(1f, 1.6f), holds = listOf(.15f, .4f), yaw = SIDE),
        "Seated cable row" to mv(2.4f,
            pose("hip" to j("x" to 95f), "knee" to j("x" to 25f), "waist" to j("x" to 15f), "shoulder" to j("x" to 85f), "elbow" to j("x" to 5f, "y" to 90f)),
            pose("hip" to j("x" to 90f), "knee" to j("x" to 25f), "waist" to j("x" to -10f), "shoulder" to j("x" to 0f), "elbow" to j("x" to 105f, "y" to 90f), "girdle" to j("y" to -15f)),
            support = SUPPORT_SEAT, props = listOf("bench", "cable_low"), moves = listOf(1f, 1.6f), holds = listOf(.15f, .4f), yaw = SIDE),
        "One-arm row" to mv(2.4f,
            pose("hip" to j("x" to 55f), "knee" to j("x" to 25f), "waist" to j("x" to 28f), "shoulderL" to j("x" to 80f), "elbowL" to j("x" to 5f, "y" to 90f),
                "shoulderR" to j("x" to 80f), "elbowR" to j("x" to 5f)),
            pose("hip" to j("x" to 55f), "knee" to j("x" to 25f), "waist" to j("x" to 28f, "y" to -8f), "shoulderL" to j("x" to 5f), "elbowL" to j("x" to 110f, "y" to 90f),
                "girdleL" to j("y" to -15f), "shoulderR" to j("x" to 80f), "elbowR" to j("x" to 5f)),
            props = listOf("dumbbell", "bench"), moves = listOf(1f, 1.6f), holds = listOf(.15f, .4f), yaw = 1.0f),
        "Triceps pushdown" to mv(2.2f,
            pose("shoulder" to j("x" to 15f), "elbow" to j("x" to 105f, "y" to 165f), "waist" to j("x" to 10f), "hip" to j("x" to 8f), "knee" to j("x" to 8f)),
            pose("shoulder" to j("x" to 5f), "elbow" to j("x" to 3f, "y" to 165f), "waist" to j("x" to 10f), "hip" to j("x" to 8f), "knee" to j("x" to 8f)),
            props = listOf("cable_high"), moves = listOf(.9f, 1.5f), holds = listOf(.1f, .35f), yaw = 1.1f),
        "Face pull" to mv(2.4f,
            pose("shoulder" to j("x" to 80f, "z" to 10f), "elbow" to j("x" to 5f), "waist" to j("x" to -5f)),
            pose("shoulder" to j("z" to 85f, "y" to 60f), "elbow" to j("x" to 110f), "girdle" to j("y" to -18f), "waist" to j("x" to -5f)),
            props = listOf("cable_high"), moves = listOf(1f, 1.6f), holds = listOf(.1f, .45f), yaw = 1.0f),
        "Cable crossover" to mv(2.6f,
            pose("shoulder" to j("z" to 75f, "x" to 25f), "elbow" to j("x" to 18f), "waist" to j("x" to 12f), "hip" to j("x" to 10f), "knee" to j("x" to 10f)),
            pose("shoulder" to j("z" to 15f, "x" to 55f), "elbow" to j("x" to 18f), "waist" to j("x" to 12f), "hip" to j("x" to 10f), "knee" to j("x" to 10f)),
            props = listOf("crossover_high"), moves = listOf(1f, 1.6f), holds = listOf(.15f, .4f), yaw = .5f),
        "Cable crunch" to mv(2.4f,
            pose("hip" to j("x" to 10f), "knee" to j("x" to 95f), "ankle" to j("x" to 40f), "shoulder" to j("x" to 150f, "z" to 15f), "elbow" to j("x" to 135f)),
            pose("hip" to j("x" to 22f), "knee" to j("x" to 95f), "ankle" to j("x" to 40f), "waist" to j("x" to 42f), "chest" to j("x" to 28f), "neck" to j("x" to 15f),
                "shoulder" to j("x" to 150f, "z" to 15f), "elbow" to j("x" to 135f)),
            support = SUPPORT_KNEES, props = listOf("mat", "cable_high"), moves = listOf(1f, 1.5f), holds = listOf(.15f, .4f), yaw = SIDE),
        "Crunch" to mv(2.4f,
            pose(onBack, "hip" to j("x" to 50f), "knee" to j("x" to 100f), "shoulder" to j("x" to 35f), "elbow" to j("x" to 125f)),
            pose(onBack, "hip" to j("x" to 50f), "knee" to j("x" to 100f), "waist" to j("x" to 40f), "chest" to j("x" to 30f), "neck" to j("x" to 25f),
                "shoulder" to j("x" to 35f), "elbow" to j("x" to 125f)),
            support = SUPPORT_FLOOR, props = listOf("mat"), moves = listOf(.9f, 1.4f), holds = listOf(.2f, .4f), yaw = SIDE),
        "Squat (bodyweight)" to mv(3f,
            pose(),
            pose("hip" to j("x" to 100f), "knee" to j("x" to 115f), "waist" to j("x" to 28f), "shoulder" to j("x" to 85f)),
            moves = listOf(1.6f, 1.1f), holds = listOf(.3f, .2f), yaw = SIDE),
        "Lunge" to mv(3f,
            pose(),
            pose("hipL" to j("x" to 80f), "kneeL" to j("x" to 90f), "hipR" to j("x" to -20f), "kneeR" to j("x" to 90f), "ankleR" to j("x" to 35f)),
            props = listOf("dumbbells"), moves = listOf(1.6f, 1.1f), holds = listOf(.3f, .2f), yaw = SIDE),
        "Calf raise" to mv(2f, pose(), pose("ankle" to j("x" to 40f)),
            props = listOf("dumbbells"), moves = listOf(.8f, 1.3f), holds = listOf(.2f, .5f), yaw = 1.0f),
        "Leg curl" to mv(2.2f, pose("hipL" to j("x" to -5f)), pose("hipL" to j("x" to -5f), "kneeL" to j("x" to 115f), "ankleL" to j("x" to -10f)),
            moves = listOf(.9f, 1.5f), holds = listOf(.1f, .4f), yaw = SIDE),
        "Walk" to mv(1.4f,
            pose("hipL" to j("x" to 0f), "hipR" to j("x" to 0f), "kneeL" to j("x" to 44f), "kneeR" to j("x" to 6f), "elbow" to j("x" to 20f)),
            pose("hipL" to j("x" to 24f), "hipR" to j("x" to -24f), "kneeL" to j("x" to 6f), "kneeR" to j("x" to 6f), "ankleL" to j("x" to 8f), "ankleR" to j("x" to -8f),
                "shoulderL" to j("x" to -20f), "shoulderR" to j("x" to 20f), "elbow" to j("x" to 20f), "waist" to j("y" to -6f)),
            pose("hipL" to j("x" to 0f), "hipR" to j("x" to 0f), "kneeL" to j("x" to 6f), "kneeR" to j("x" to 44f), "elbow" to j("x" to 20f)),
            pose("hipL" to j("x" to -24f), "hipR" to j("x" to 24f), "kneeL" to j("x" to 6f), "kneeR" to j("x" to 6f), "ankleL" to j("x" to -8f), "ankleR" to j("x" to 8f),
                "shoulderL" to j("x" to 20f), "shoulderR" to j("x" to -20f), "elbow" to j("x" to 20f), "waist" to j("y" to 6f)),
            yaw = 1.0f),
        "Run" to mv(0.8f,
            pose("hipL" to j("x" to 10f), "hipR" to j("x" to 10f), "kneeL" to j("x" to 95f), "kneeR" to j("x" to 20f), "elbow" to j("x" to 90f), "waist" to j("x" to 8f)),
            pose("hipL" to j("x" to 45f), "hipR" to j("x" to -25f), "kneeL" to j("x" to 30f), "kneeR" to j("x" to 25f), "ankleR" to j("x" to 30f),
                "shoulderL" to j("x" to -35f), "shoulderR" to j("x" to 40f), "elbow" to j("x" to 90f), "waist" to j("x" to 8f, "y" to -8f)),
            pose("hipL" to j("x" to 10f), "hipR" to j("x" to 10f), "kneeL" to j("x" to 20f), "kneeR" to j("x" to 95f), "elbow" to j("x" to 90f), "waist" to j("x" to 8f)),
            pose("hipL" to j("x" to -25f), "hipR" to j("x" to 45f), "kneeL" to j("x" to 25f), "kneeR" to j("x" to 30f), "ankleL" to j("x" to 30f),
                "shoulderL" to j("x" to 40f), "shoulderR" to j("x" to -35f), "elbow" to j("x" to 90f), "waist" to j("x" to 8f, "y" to 8f)),
            yaw = SIDE),
        "Cycling" to mv(1.2f,
            pose("hipL" to j("x" to 95f), "kneeL" to j("x" to 120f), "hipR" to j("x" to 55f), "kneeR" to j("x" to 60f), "waist" to j("x" to 35f), "shoulder" to j("x" to 70f), "elbow" to j("x" to 20f)),
            pose("hipL" to j("x" to 75f), "kneeL" to j("x" to 70f), "hipR" to j("x" to 75f), "kneeR" to j("x" to 110f), "waist" to j("x" to 35f), "shoulder" to j("x" to 70f), "elbow" to j("x" to 20f)),
            pose("hipL" to j("x" to 55f), "kneeL" to j("x" to 60f), "hipR" to j("x" to 95f), "kneeR" to j("x" to 120f), "waist" to j("x" to 35f), "shoulder" to j("x" to 70f), "elbow" to j("x" to 20f)),
            pose("hipL" to j("x" to 75f), "kneeL" to j("x" to 110f), "hipR" to j("x" to 75f), "kneeR" to j("x" to 70f), "waist" to j("x" to 35f), "shoulder" to j("x" to 70f), "elbow" to j("x" to 20f)),
            support = SUPPORT_SEAT, props = listOf("bench"), yaw = SIDE),
        "Hold (still)" to mv(2f, pose()),
    ).mapValuesTo(linkedMapOf()) { (name, m) -> m.copy(preset = name) }

    /** movements for the starter exercises */
    val forSeed: Map<String, String> = mapOf(
        "seed_bench" to "Bench press", "seed_ohp" to "Shoulder press", "seed_squat" to "Squat", "seed_deadlift" to "Deadlift",
        "seed_pullup" to "Pull-up", "seed_row" to "Bent-over row", "seed_db_row" to "One-arm row", "seed_curl" to "Biceps curl",
        "seed_pushdown" to "Triceps pushdown", "seed_lateral" to "Lateral raise", "seed_lunge" to "Lunge", "seed_legcurl" to "Leg curl",
        "seed_calf" to "Calf raise", "seed_crunch" to "Cable crunch", "seed_facepull" to "Face pull", "seed_run" to "Run", "seed_bike" to "Cycling",
    )
}
