package com.fitnesssupernova.data

/** Starter content so a fresh install has something to play with. */
object Seed {
    private fun ex(id: String, name: String, desc: String, strain: Map<String, Int>, type: ExType = ExType.WEIGHTS, uni: Boolean = false) =
        Exercise(id = id, name = name, desc = desc, type = type, strain = strain, unilateral = uni)

    val exercises = listOf(
        ex("seed_bench", "Bench press", "Barbell press lying on a flat bench.",
            mapOf("pecs" to 38, "pecc" to 12, "dela" to 15, "trilat" to 9, "trimed" to 9, "trilong" to 7, "serr" to 5, "pmin" to 5)),
        ex("seed_ohp", "Overhead press", "Standing barbell press from the shoulders to lockout.",
            mapOf("dela" to 30, "dell" to 18, "trilat" to 10, "trimed" to 9, "trilong" to 6, "trapu" to 7, "serr" to 6, "pecc" to 5,
                "supra" to 3, "rect" to 3, "eobl" to 3)),
        ex("seed_squat", "Back squat", "Barbell on the upper back, squat to depth.",
            mapOf("vl" to 14, "vm" to 13, "vi" to 12, "rf" to 6, "gmax" to 22, "addm" to 12, "addl" to 3, "erec" to 10,
                "sol" to 3, "rect" to 3, "bf" to 2)),
        ex("seed_deadlift", "Deadlift", "Lift the barbell from the floor to standing.",
            mapOf("gmax" to 22, "erec" to 22, "bf" to 8, "st" to 8, "sm" to 8, "vl" to 4, "vm" to 3, "vi" to 3, "addm" to 6,
                "trapm" to 5, "trapu" to 3, "fds" to 3, "lat" to 5)),
        ex("seed_pullup", "Pull-up", "Hang from a bar and pull the chin over it. Weight 0 = bodyweight.",
            mapOf("lat" to 40, "bic" to 12, "brach" to 8, "brad" to 5, "termaj" to 8, "rhomb" to 8, "trapl" to 7, "delp" to 4,
                "fds" to 4, "infra" to 2, "pmin" to 2)),
        ex("seed_row", "Barbell row", "Bent-over row to the lower chest.",
            mapOf("lat" to 28, "trapm" to 15, "rhomb" to 13, "delp" to 10, "bic" to 10, "brach" to 5, "erec" to 8,
                "termaj" to 5, "infra" to 3, "brad" to 3)),
        ex("seed_db_row", "One-arm dumbbell row", "Row one dumbbell with one hand braced on a bench.",
            mapOf("lat" to 35, "trapm" to 12, "rhomb" to 12, "delp" to 10, "bic" to 12, "brach" to 5, "termaj" to 7,
                "fds" to 4, "brad" to 3), uni = true),
        ex("seed_curl", "Biceps curl", "Dumbbell or barbell curl.",
            mapOf("bic" to 65, "brach" to 22, "brad" to 10, "fcr" to 3)),
        ex("seed_pushdown", "Triceps pushdown", "Cable pushdown with straight bar or rope.",
            mapOf("trilat" to 35, "trimed" to 30, "trilong" to 25, "anc" to 5, "ecu" to 5)),
        ex("seed_lateral", "Lateral raise", "Raise dumbbells out to the sides up to shoulder height.",
            mapOf("dell" to 70, "supra" to 10, "trapu" to 12, "dela" to 8)),
        ex("seed_lunge", "Walking lunge", "Step forward into a lunge, one leg at a time.",
            mapOf("gmax" to 32, "vl" to 13, "vm" to 12, "vi" to 10, "rf" to 5, "gmed" to 10, "addm" to 10, "bf" to 3,
                "sol" to 3, "tfl" to 2), uni = true),
        ex("seed_legcurl", "Leg curl", "Machine hamstring curl.",
            mapOf("bf" to 30, "st" to 25, "sm" to 25, "gasm" to 8, "gasl" to 7, "grac" to 3, "sart" to 2)),
        ex("seed_calf", "Calf raise", "Standing calf raise.", mapOf("gasm" to 38, "gasl" to 32, "sol" to 25, "pl" to 5)),
        ex("seed_crunch", "Cable crunch", "Kneeling crunch on a cable stack.", mapOf("rect" to 75, "eobl" to 15, "iobl" to 10)),
        ex("seed_facepull", "Face pull", "Cable pulled to the face with external rotation.",
            mapOf("delp" to 38, "infra" to 20, "termin" to 7, "trapm" to 18, "rhomb" to 12, "trapl" to 5)),
        ex("seed_run", "Running", "Steady run outdoors or on a treadmill.",
            mapOf("vl" to 8, "vm" to 7, "vi" to 6, "rf" to 6, "gasm" to 10, "gasl" to 8, "sol" to 12, "bf" to 5, "st" to 4,
                "sm" to 4, "gmax" to 12, "gmed" to 5, "ta" to 5, "tfl" to 3, "sart" to 2, "addl" to 3),
            type = ExType.CARDIO),
        ex("seed_bike", "Cycling", "Road or stationary bike.",
            mapOf("vl" to 14, "vm" to 13, "vi" to 10, "rf" to 8, "gmax" to 18, "bf" to 6, "st" to 5, "sm" to 4,
                "gasm" to 8, "gasl" to 6, "sol" to 6, "ta" to 2), type = ExType.CARDIO),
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

    /** starter exercises with their movements */
    /**
     * Gives starter exercises their ready-made movement and keeps unedited ready-made movements up to date.
     * [fromVersion] < 2: movements of starter exercises saved before presets were tracked are replaced too.
     */
    fun withMovements(list: List<Exercise>, fromVersion: Int = DATA_VERSION) = list.map { e ->
        val m = e.movement
        val preset = m?.preset?.let { com.fitnesssupernova.anim.Presets.all[it] }
        when {
            // refreshed with the app, keeping the user's choice of equipment
            preset != null -> if (preset == m.copy(gear = emptyMap())) e else e.copy(movement = preset.copy(gear = m.gear))
            m == null || (fromVersion < 2 && m.preset == null && e.id in com.fitnesssupernova.anim.Presets.forSeed) ->
                com.fitnesssupernova.anim.Presets.forSeed[e.id]?.let { e.copy(movement = com.fitnesssupernova.anim.Presets.all[it]) } ?: e
            else -> e
        }
    }

    fun initial() = AppData(exercises = withMovements(exercises), routines = routines)
}
