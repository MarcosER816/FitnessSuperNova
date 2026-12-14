package com.fitnesssupernova.anim

import com.fitnesssupernova.data.Movement

/**
 * Ready-made movements. The first seven are the reference's own (tools/muscle_reference.html, MOVES),
 * written as keyframes; the rest are made the same way for the other common exercises.
 * Angles in degrees on the joints of anim/Skeleton.kt; x = bend / raise forward, z = raise sideways, y = twist.
 */
object Presets {
    private fun j(vararg a: Pair<String, Float>) = mapOf(*a)
    private fun pose(vararg p: Pair<String, Map<String, Float>>) = mapOf(*p)
    private fun mv(seconds: Float, vararg keys: Map<String, Map<String, Float>>) = Movement(keys.toList(), seconds)

    val all: Map<String, Movement> = linkedMapOf(
        "Biceps curl" to mv(2.4f,
            pose("elbow" to j("x" to 5f)),
            pose("elbow" to j("x" to 130f), "shoulder" to j("x" to 12f), "wrist" to j("x" to 15f))),
        "Shoulder press" to mv(2.6f,
            pose("shoulder" to j("x" to 75f, "z" to 15f), "elbow" to j("x" to 130f)),
            pose("shoulder" to j("x" to 170f, "z" to 15f), "elbow" to j("x" to 5f))),
        "Lateral raise" to mv(2.4f,
            pose("shoulder" to j("z" to 8f), "elbow" to j("x" to 15f)),
            pose("shoulder" to j("z" to 90f), "elbow" to j("x" to 15f))),
        "Squat" to mv(3f,
            pose(),
            pose("hip" to j("x" to 100f), "knee" to j("x" to 115f), "ankle" to j("x" to -28f), "waist" to j("x" to 28f), "shoulder" to j("x" to 85f))),
        "Calf raise" to mv(2f, pose(), pose("ankle" to j("x" to 42f))),
        "Crunch" to mv(2.4f, pose(), pose("waist" to j("x" to 45f), "chest" to j("x" to 30f), "neck" to j("x" to 25f))),
        "Walk" to mv(1.4f,
            pose("hipL" to j("x" to 0f), "hipR" to j("x" to 0f), "kneeL" to j("x" to 44f), "kneeR" to j("x" to 6f), "elbow" to j("x" to 20f)),
            pose("hipL" to j("x" to 24f), "hipR" to j("x" to -24f), "kneeL" to j("x" to 6f), "kneeR" to j("x" to 6f), "ankleL" to j("x" to 8f), "ankleR" to j("x" to -8f),
                "shoulderL" to j("x" to -20f), "shoulderR" to j("x" to 20f), "elbow" to j("x" to 20f), "waist" to j("y" to -6f)),
            pose("hipL" to j("x" to 0f), "hipR" to j("x" to 0f), "kneeL" to j("x" to 6f), "kneeR" to j("x" to 44f), "elbow" to j("x" to 20f)),
            pose("hipL" to j("x" to -24f), "hipR" to j("x" to 24f), "kneeL" to j("x" to 6f), "kneeR" to j("x" to 6f), "ankleL" to j("x" to -8f), "ankleR" to j("x" to 8f),
                "shoulderL" to j("x" to 20f), "shoulderR" to j("x" to -20f), "elbow" to j("x" to 20f), "waist" to j("y" to 6f))),
        "Run" to mv(0.8f,
            pose("hipL" to j("x" to 10f), "hipR" to j("x" to 10f), "kneeL" to j("x" to 95f), "kneeR" to j("x" to 20f), "elbow" to j("x" to 90f), "waist" to j("x" to 8f)),
            pose("hipL" to j("x" to 45f), "hipR" to j("x" to -25f), "kneeL" to j("x" to 30f), "kneeR" to j("x" to 25f), "ankleR" to j("x" to 30f),
                "shoulderL" to j("x" to -35f), "shoulderR" to j("x" to 40f), "elbow" to j("x" to 90f), "waist" to j("x" to 8f, "y" to -8f)),
            pose("hipL" to j("x" to 10f), "hipR" to j("x" to 10f), "kneeL" to j("x" to 20f), "kneeR" to j("x" to 95f), "elbow" to j("x" to 90f), "waist" to j("x" to 8f)),
            pose("hipL" to j("x" to -25f), "hipR" to j("x" to 45f), "kneeL" to j("x" to 25f), "kneeR" to j("x" to 30f), "ankleL" to j("x" to 30f),
                "shoulderL" to j("x" to 40f), "shoulderR" to j("x" to -35f), "elbow" to j("x" to 90f), "waist" to j("x" to 8f, "y" to 8f))),
        "Cycling" to mv(1.2f,
            pose("hipL" to j("x" to 95f), "kneeL" to j("x" to 120f), "hipR" to j("x" to 55f), "kneeR" to j("x" to 60f), "waist" to j("x" to 35f), "shoulder" to j("x" to 70f), "elbow" to j("x" to 20f)),
            pose("hipL" to j("x" to 75f), "kneeL" to j("x" to 70f), "hipR" to j("x" to 75f), "kneeR" to j("x" to 110f), "waist" to j("x" to 35f), "shoulder" to j("x" to 70f), "elbow" to j("x" to 20f)),
            pose("hipL" to j("x" to 55f), "kneeL" to j("x" to 60f), "hipR" to j("x" to 95f), "kneeR" to j("x" to 120f), "waist" to j("x" to 35f), "shoulder" to j("x" to 70f), "elbow" to j("x" to 20f)),
            pose("hipL" to j("x" to 75f), "kneeL" to j("x" to 110f), "hipR" to j("x" to 75f), "kneeR" to j("x" to 70f), "waist" to j("x" to 35f), "shoulder" to j("x" to 70f), "elbow" to j("x" to 20f))),
        "Chest press" to mv(2.4f,
            pose("shoulder" to j("x" to 60f, "z" to 30f), "elbow" to j("x" to 115f), "girdle" to j("y" to -10f)),
            pose("shoulder" to j("x" to 90f, "z" to 8f), "elbow" to j("x" to 5f), "girdle" to j("y" to 8f))),
        "Deadlift" to mv(3f,
            pose("hip" to j("x" to 75f), "knee" to j("x" to 55f), "ankle" to j("x" to -15f), "waist" to j("x" to 25f), "shoulder" to j("x" to 75f)),
            pose()),
        "Pull-up" to mv(2.6f,
            pose("shoulder" to j("z" to 170f), "elbow" to j("x" to 10f), "knee" to j("x" to 30f)),
            pose("shoulder" to j("z" to 45f, "x" to 10f), "elbow" to j("x" to 125f), "knee" to j("x" to 30f), "girdle" to j("y" to -12f))),
        "Bent-over row" to mv(2.4f,
            pose("hip" to j("x" to 45f), "knee" to j("x" to 25f), "waist" to j("x" to 25f), "shoulder" to j("x" to 70f), "elbow" to j("x" to 10f)),
            pose("hip" to j("x" to 45f), "knee" to j("x" to 25f), "waist" to j("x" to 25f), "shoulder" to j("x" to 5f), "elbow" to j("x" to 105f), "girdle" to j("y" to -15f))),
        "One-arm row" to mv(2.4f,
            pose("hip" to j("x" to 50f), "knee" to j("x" to 25f), "waist" to j("x" to 30f), "shoulderL" to j("x" to 80f), "elbowL" to j("x" to 10f),
                "shoulderR" to j("x" to 80f), "elbowR" to j("x" to 5f)),
            pose("hip" to j("x" to 50f), "knee" to j("x" to 25f), "waist" to j("x" to 30f, "y" to -8f), "shoulderL" to j("x" to 5f), "elbowL" to j("x" to 110f),
                "girdleL" to j("y" to -15f), "shoulderR" to j("x" to 80f), "elbowR" to j("x" to 5f))),
        "Triceps pushdown" to mv(2.2f,
            pose("shoulder" to j("x" to 15f), "elbow" to j("x" to 105f), "waist" to j("x" to 8f)),
            pose("shoulder" to j("x" to 5f), "elbow" to j("x" to 5f), "waist" to j("x" to 8f))),
        "Lunge" to mv(3f,
            pose(),
            pose("hipL" to j("x" to 80f), "kneeL" to j("x" to 90f), "ankleL" to j("x" to -15f), "hipR" to j("x" to -20f), "kneeR" to j("x" to 90f), "ankleR" to j("x" to 35f))),
        "Leg curl" to mv(2.2f, pose("hipL" to j("x" to -5f)), pose("hipL" to j("x" to -5f), "kneeL" to j("x" to 115f), "ankleL" to j("x" to -10f))),
        "Face pull" to mv(2.4f,
            pose("shoulder" to j("x" to 85f, "z" to 10f), "elbow" to j("x" to 5f)),
            pose("shoulder" to j("z" to 85f, "y" to 60f), "elbow" to j("x" to 110f), "girdle" to j("y" to -18f))),
        "Hold (still)" to mv(2f, pose()),
    )

    /** movements for the starter exercises */
    val forSeed: Map<String, String> = mapOf(
        "seed_bench" to "Chest press", "seed_ohp" to "Shoulder press", "seed_squat" to "Squat", "seed_deadlift" to "Deadlift",
        "seed_pullup" to "Pull-up", "seed_row" to "Bent-over row", "seed_db_row" to "One-arm row", "seed_curl" to "Biceps curl",
        "seed_pushdown" to "Triceps pushdown", "seed_lateral" to "Lateral raise", "seed_lunge" to "Lunge", "seed_legcurl" to "Leg curl",
        "seed_calf" to "Calf raise", "seed_crunch" to "Crunch", "seed_facepull" to "Face pull", "seed_run" to "Run", "seed_bike" to "Cycling",
    )
}
