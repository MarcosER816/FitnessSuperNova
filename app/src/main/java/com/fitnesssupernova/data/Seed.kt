package com.fitnesssupernova.data

/** Starter content so a fresh install has something to play with. */
object Seed {
    private fun ex(id: String, name: String, desc: String, strain: Map<String, Int>, type: ExType = ExType.WEIGHTS, uni: Boolean = false) =
        Exercise(id = id, name = name, desc = desc, type = type, strain = strain, unilateral = uni)

    val exercises = listOf(
        ex("seed_bench", "Bench press", "Barbell press lying on a flat bench.",
            mapOf("pec_mid" to 45, "pec_upper" to 15, "delt_front" to 15, "triceps" to 20, "serratus" to 5)),
        ex("seed_ohp", "Overhead press", "Standing barbell press from the shoulders to lockout.",
            mapOf("delt_front" to 35, "delt_side" to 20, "triceps" to 25, "traps_upper" to 10, "abs" to 5, "pec_upper" to 5)),
        ex("seed_squat", "Back squat", "Barbell on the upper back, squat to depth.",
            mapOf("quads" to 45, "glute_max" to 25, "adductors" to 15, "erectors" to 10, "abs" to 5)),
        ex("seed_deadlift", "Deadlift", "Lift the barbell from the floor to standing.",
            mapOf("hamstrings" to 25, "glute_max" to 25, "erectors" to 25, "quads" to 10, "traps_mid" to 5, "forearm_flex" to 5, "lats" to 5)),
        ex("seed_pullup", "Pull-up", "Hang from a bar and pull the chin over it. Weight 0 = bodyweight.",
            mapOf("lats" to 45, "biceps" to 20, "teres_major" to 10, "rhomboids" to 10, "brachialis" to 5, "traps_low" to 5, "forearm_flex" to 5)),
        ex("seed_row", "Barbell row", "Bent-over row to the lower chest.",
            mapOf("lats" to 30, "traps_mid" to 20, "rhomboids" to 15, "delt_rear" to 10, "biceps" to 15, "erectors" to 10)),
        ex("seed_db_row", "One-arm dumbbell row", "Row one dumbbell with one hand braced on a bench.",
            mapOf("lats" to 40, "traps_mid" to 15, "rhomboids" to 15, "delt_rear" to 10, "biceps" to 15, "forearm_flex" to 5), uni = true),
        ex("seed_curl", "Biceps curl", "Dumbbell or barbell curl.",
            mapOf("biceps" to 70, "brachialis" to 20, "brachioradialis" to 10)),
        ex("seed_pushdown", "Triceps pushdown", "Cable pushdown with straight bar or rope.",
            mapOf("triceps" to 90, "forearm_ext" to 10)),
        ex("seed_lateral", "Lateral raise", "Raise dumbbells out to the sides up to shoulder height.",
            mapOf("delt_side" to 75, "traps_upper" to 15, "delt_front" to 10)),
        ex("seed_lunge", "Walking lunge", "Step forward into a lunge, one leg at a time.",
            mapOf("quads" to 40, "glute_max" to 35, "adductors" to 10, "glute_med" to 10, "hamstrings" to 5), uni = true),
        ex("seed_legcurl", "Leg curl", "Machine hamstring curl.", mapOf("hamstrings" to 85, "calves" to 15)),
        ex("seed_calf", "Calf raise", "Standing calf raise.", mapOf("calves" to 70, "soleus" to 30)),
        ex("seed_crunch", "Cable crunch", "Kneeling crunch on a cable stack.", mapOf("abs" to 75, "obliques" to 20, "transverse" to 5)),
        ex("seed_facepull", "Face pull", "Cable pulled to the face with external rotation.",
            mapOf("delt_rear" to 40, "rotator_cuff" to 25, "traps_mid" to 20, "rhomboids" to 15)),
        ex("seed_run", "Running", "Steady run outdoors or on a treadmill.",
            mapOf("quads" to 25, "calves" to 25, "hamstrings" to 15, "glute_max" to 15, "hip_flexors" to 10, "soleus" to 5, "tibialis" to 5),
            type = ExType.CARDIO),
        ex("seed_bike", "Cycling", "Road or stationary bike.",
            mapOf("quads" to 45, "glute_max" to 20, "hamstrings" to 15, "calves" to 15, "hip_flexors" to 5), type = ExType.CARDIO),
    )

    private fun lift(id: String, reps: Int, weight: Double, sets: Int = 3) =
        RoutineItem(exerciseId = id, sets = List(sets) { SetPlan(reps, weight) })

    val routines = listOf(
        Routine("seed_r_push", "Push day", "Chest, shoulders and triceps.", items = listOf(
            lift("seed_bench", 8, 60.0), lift("seed_ohp", 8, 35.0), lift("seed_lateral", 12, 8.0), lift("seed_pushdown", 12, 25.0))),
        Routine("seed_r_pull", "Pull day", "Back, rear delts and biceps.", items = listOf(
            lift("seed_pullup", 8, 0.0), lift("seed_row", 8, 50.0), lift("seed_facepull", 15, 15.0), lift("seed_curl", 10, 12.0))),
        Routine("seed_r_legs", "Leg day", "Quads, hamstrings, glutes and calves.", items = listOf(
            lift("seed_squat", 6, 80.0, 4), lift("seed_legcurl", 10, 40.0), lift("seed_lunge", 10, 12.0), lift("seed_calf", 12, 40.0))),
        Routine("seed_r_cardio", "Easy cardio", "Zone 2 run with core finisher.", items = listOf(
            RoutineItem("seed_run", sets = emptyList(), minutes = 25.0, intensity = 5.0, kmh = 9.0), lift("seed_crunch", 15, 20.0))),
    )

    fun initial() = AppData(exercises = exercises, routines = routines)
}
