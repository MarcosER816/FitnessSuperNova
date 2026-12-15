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
        // added in data version 3 (also given to existing users once, see [withNewStarters])
        ex("seed_preacher", "Preacher curl", "Low-cable curl with the upper arms on an arm rest (preacher pad).",
            mapOf("bic" to 55, "brach" to 30, "brad" to 12, "fcr" to 3)),
        ex("seed_deadhang", "Dead hang", "Hang from a bar with straight arms. Log the seconds as reps; weight 0 = bodyweight.",
            mapOf("fds" to 25, "fcu" to 10, "fcr" to 10, "palm" to 5, "lat" to 15, "termaj" to 5, "trapl" to 10, "rhomb" to 5,
                "then" to 5, "hypo" to 5, "brad" to 5)),
        ex("seed_zottman", "Zottman hammer curl", "Curl up with a hammer grip, turn the palms down at the top, lower slowly.",
            mapOf("brach" to 30, "brad" to 30, "bic" to 25, "ecrl" to 5, "extd" to 5, "ecrb" to 5)),
        ex("seed_y_raise", "Incline dumbbell Y raise", "Chest on an incline bench, raise the dumbbells overhead in a Y.",
            mapOf("trapl" to 30, "dell" to 20, "delp" to 10, "trapm" to 15, "serr" to 10, "infra" to 5, "supra" to 5, "rhomb" to 5)),
        ex("seed_roman_chair", "Roman chair leg raise", "Forearms on the pads of a captain's chair, raise the straight legs.",
            mapOf("rect" to 35, "eobl" to 12, "iobl" to 10, "rf" to 15, "sart" to 6, "tfl" to 6, "pect" to 6, "addl" to 5, "lat" to 5)),
        ex("seed_pressdown_bar", "Triceps pressdown with bar", "High cable, straight bar, overhand grip, elbows at the sides.",
            mapOf("trilat" to 35, "trimed" to 30, "trilong" to 25, "anc" to 5, "ecu" to 5)),
        ex("seed_chinup", "Chin-up", "Pull-up with the palms facing you. Weight 0 = bodyweight.",
            mapOf("lat" to 32, "bic" to 20, "brach" to 10, "brad" to 5, "termaj" to 8, "rhomb" to 7, "trapl" to 6, "pecs" to 5, "fds" to 4, "delp" to 3)),
        ex("seed_kickback", "Cable triceps kickback", "Hinged forward, upper arm along the body, straighten the elbow against a low cable.",
            mapOf("trilong" to 35, "trilat" to 30, "trimed" to 25, "anc" to 5, "delp" to 5), uni = true),
        ex("seed_close_dip", "Close-grip dip", "Upright dip on narrow bars, elbows tucked, for the triceps.",
            mapOf("trilat" to 25, "trimed" to 20, "trilong" to 15, "anc" to 4, "pecs" to 15, "pecc" to 6, "dela" to 10, "pmin" to 5)),
        ex("seed_pushup", "Push-up", "Hands under the shoulders, body straight, chest to the floor.",
            mapOf("pecs" to 35, "pecc" to 10, "dela" to 15, "trilat" to 10, "trimed" to 8, "trilong" to 5, "serr" to 7, "rect" to 5, "eobl" to 5)),
        ex("seed_diamond_pushup", "Diamond push-up", "Push-up with the hands together under the chest.",
            mapOf("trilat" to 18, "trimed" to 16, "trilong" to 10, "anc" to 4, "pecs" to 25, "pecc" to 8, "dela" to 10, "serr" to 4, "rect" to 5)),
        ex("seed_leanin_lateral", "Lean-in dumbbell lateral raise", "One-arm lateral raise with the trunk leaning toward the working side.",
            mapOf("dell" to 70, "supra" to 12, "trapu" to 8, "dela" to 5, "delp" to 5), uni = true),
        ex("seed_db_ohp", "Dumbbell overhead press", "Standing press of two dumbbells from the shoulders to overhead.",
            mapOf("dela" to 30, "dell" to 20, "trilat" to 10, "trimed" to 9, "trilong" to 6, "trapu" to 8, "serr" to 7, "pecc" to 5, "supra" to 2, "rect" to 3)),
        ex("seed_cable_deadlift", "Cable deadlift", "Deadlift a bar on the low cable from the floor to standing.",
            mapOf("gmax" to 24, "erec" to 20, "bf" to 9, "st" to 8, "sm" to 8, "addm" to 7, "vl" to 4, "vm" to 3, "vi" to 3, "trapm" to 5, "lat" to 5, "fds" to 4)),
        ex("seed_wide_pulldown", "Wide-grip lat pulldown", "Wide overhand bar pulled to the upper chest.",
            mapOf("lat" to 40, "termaj" to 10, "rhomb" to 8, "trapl" to 8, "trapm" to 5, "delp" to 6, "bic" to 10, "brach" to 6, "brad" to 4, "pmin" to 3)),
        ex("seed_neutral_pulldown", "Neutral-grip lat pulldown", "Close handle with the palms facing, pulled to the chest.",
            mapOf("lat" to 38, "termaj" to 8, "rhomb" to 7, "trapl" to 7, "bic" to 12, "brach" to 12, "brad" to 8, "delp" to 4, "pecs" to 4)),
        ex("seed_cable_row", "Seated cable row", "Seated, pull the low-cable handle to the belly.",
            mapOf("lat" to 28, "trapm" to 16, "rhomb" to 14, "delp" to 10, "bic" to 10, "brach" to 6, "brad" to 4, "erec" to 7, "termaj" to 5)),
        ex("seed_cable_pullover", "Cable lat pullover", "Straight arms, pull the high-cable bar from overhead down to the thighs.",
            mapOf("lat" to 45, "termaj" to 15, "pecs" to 12, "trilong" to 10, "serr" to 8, "delp" to 5, "rect" to 5)),
        // warm-ups, added in data version 4: at least one per muscle group, light and body weight
        ex("seed_wu_arm_circles", "Arm circles", "Arms out to the sides, draw small circles, then bigger ones; switch direction halfway. 15–20 each way.",
            mapOf("dell" to 35, "dela" to 25, "delp" to 15, "supra" to 10, "trapu" to 10, "infra" to 5), type = ExType.WARMUP),
        ex("seed_wu_shoulder_rot", "Shoulder rotations", "Elbows up at shoulder height and bent 90°; rotate the forearms up and down slowly. Wakes up the rotator cuff before pressing and pulling.",
            mapOf("infra" to 30, "termin" to 20, "supra" to 15, "dell" to 15, "delp" to 10, "dela" to 10), type = ExType.WARMUP),
        ex("seed_wu_arm_swings", "Arm swings (open and hug)", "Swing the arms open wide behind you, then hug across the chest. Loosens the chest and upper back.",
            mapOf("pecs" to 25, "pecc" to 15, "delp" to 20, "dela" to 15, "rhomb" to 15, "trapm" to 10), type = ExType.WARMUP),
        ex("seed_wu_cat_cow", "Cat-cow", "On hands and knees: round the back up (cat), then let the belly sink and look up (cow). Slow, with the breath.",
            mapOf("erec" to 40, "rect" to 20, "trapm" to 10, "rhomb" to 10, "eobl" to 10, "iobl" to 10), type = ExType.WARMUP),
        ex("seed_wu_twists", "Trunk twists", "Standing, elbows up, turn the trunk from side to side with the hips facing forward.",
            mapOf("eobl" to 30, "iobl" to 30, "erec" to 20, "rect" to 10, "lat" to 10), type = ExType.WARMUP),
        ex("seed_wu_dead_bug", "Dead bug", "On the back, knees and arms up; lower the opposite arm and leg, keeping the lower back on the floor. Alternate.",
            mapOf("rect" to 35, "eobl" to 15, "iobl" to 15, "serr" to 15, "rf" to 10, "dela" to 10), type = ExType.WARMUP),
        ex("seed_wu_neck", "Neck rolls", "Slowly nod, tilt to each side and look up, rolling the head around. Gentle, no forcing.",
            mapOf("scm" to 25, "splc" to 25, "trapu" to 20, "levs" to 15, "scal" to 15), type = ExType.WARMUP),
        ex("seed_wu_wrists", "Wrist rolls", "Elbows bent, roll the wrists in circles both ways. Before curls, presses and anything you grip hard.",
            mapOf("fcr" to 20, "fcu" to 15, "ecrl" to 15, "ecrb" to 15, "ecu" to 15, "fds" to 10, "brad" to 10), type = ExType.WARMUP),
        ex("seed_wu_arm_pumps", "Arm pumps", "Quickly bend and straighten the elbows, palms forward, to bring blood to the biceps and triceps.",
            mapOf("bic" to 40, "brach" to 25, "brad" to 15, "trilong" to 10, "trilat" to 10), type = ExType.WARMUP),
        ex("seed_wu_leg_swings", "Leg swings", "Hold on to something if you need; swing one leg forward and back, growing the range. Then the other leg.",
            mapOf("rf" to 20, "bf" to 20, "gmax" to 15, "st" to 10, "sm" to 10, "tfl" to 10, "addl" to 10, "sart" to 5), type = ExType.WARMUP, uni = true),
        ex("seed_wu_hip_opener", "Hip opener", "Lift the knee up in front, then open it out to the side and put the foot down (open the gate). Then the other leg.",
            mapOf("gmed" to 25, "gmax" to 20, "tfl" to 15, "addl" to 15, "addm" to 10, "sart" to 10, "pect" to 5), type = ExType.WARMUP, uni = true),
        ex("seed_wu_air_squat", "Air squat", "Body-weight squat, slow and deep, arms forward. Before any leg day.",
            mapOf("gmax" to 25, "vl" to 20, "vm" to 15, "rf" to 10, "vi" to 10, "addm" to 10, "erec" to 5, "sol" to 5), type = ExType.WARMUP),
        ex("seed_wu_bridge", "Glute bridge", "On the back, knees bent; push the hips up squeezing the glutes, hold a moment, lower.",
            mapOf("gmax" to 45, "bf" to 15, "st" to 10, "sm" to 10, "erec" to 10, "gmed" to 10), type = ExType.WARMUP),
        ex("seed_wu_calves", "Bodyweight calf raises", "Rise onto the toes and lower slowly, no weight. Warms the calves and ankles.",
            mapOf("sol" to 35, "gasm" to 35, "gasl" to 25, "pl" to 5), type = ExType.WARMUP),
        // stretches, added in data version 5: held after the work, reps = seconds; at least one per muscle group
        ex("seed_st_chest", "Doorway chest stretch", "Arms out at shoulder height against a doorframe (or just open wide); lean through until the chest stretches. Hold 30 s.",
            mapOf("pecs" to 40, "pecc" to 25, "dela" to 20, "pmin" to 15), type = ExType.STRETCH),
        ex("seed_st_cross_body", "Cross-body shoulder stretch", "Bring one straight arm across the chest and pull it in at the elbow with the other hand. Hold each side.",
            mapOf("delp" to 40, "infra" to 20, "termin" to 15, "rhomb" to 15, "trapm" to 10), type = ExType.STRETCH, uni = true),
        ex("seed_st_triceps", "Overhead triceps stretch", "Reach one hand down the back, elbow up, and press the elbow back with the other hand. Hold each side.",
            mapOf("trilong" to 50, "trilat" to 15, "trimed" to 10, "lat" to 15, "termaj" to 10), type = ExType.STRETCH, uni = true),
        ex("seed_st_wrist", "Wrist flexor stretch", "Arm straight in front, palm up; pull the fingers back with the other hand. Hold each side.",
            mapOf("fcr" to 25, "fcu" to 20, "fds" to 20, "palm" to 10, "bic" to 15, "brach" to 10), type = ExType.STRETCH, uni = true),
        ex("seed_st_childs_pose", "Child's pose", "Kneel, sit back on the heels and reach the arms forward on the floor; let the back round and relax. Hold 30–60 s.",
            mapOf("lat" to 35, "erec" to 30, "termaj" to 10, "trapl" to 10, "gmax" to 10, "rhomb" to 5), type = ExType.STRETCH),
        ex("seed_st_side_bend", "Standing side bend", "Reach one arm overhead and lean to the other side, hips still. Stretches the lats and obliques. Hold each side.",
            mapOf("lat" to 40, "eobl" to 20, "iobl" to 15, "termaj" to 10, "erec" to 10, "serr" to 5), type = ExType.STRETCH, uni = true),
        ex("seed_st_cobra", "Cobra stretch", "Lying face down, push the chest up with the arms, hips on the floor; look ahead. Stretches the abs.",
            mapOf("rect" to 45, "eobl" to 15, "iobl" to 15, "pecs" to 10, "rf" to 5, "dela" to 10), type = ExType.STRETCH),
        ex("seed_st_neck", "Neck side stretch", "Tilt the ear toward the shoulder and let the hand rest on the head, the other shoulder down. Gentle. Hold each side.",
            mapOf("trapu" to 30, "scal" to 25, "levs" to 20, "scm" to 15, "splc" to 10), type = ExType.STRETCH, uni = true),
        ex("seed_st_quad", "Standing quad stretch", "Standing on one leg, pull the other heel to the glute, knees together, hips forward. Hold each side.",
            mapOf("rf" to 35, "vl" to 20, "vm" to 15, "vi" to 15, "tfl" to 10, "sart" to 5), type = ExType.STRETCH, uni = true),
        ex("seed_st_forward_fold", "Seated forward fold", "Sit with straight legs and fold forward from the hips toward the toes, back long. Hold 30–60 s.",
            mapOf("bf" to 25, "st" to 20, "sm" to 20, "erec" to 15, "gasm" to 10, "gasl" to 5, "gmax" to 5), type = ExType.STRETCH),
        ex("seed_st_calf", "Calf stretch", "Hands on a wall, one leg back straight with the heel down; lean in until the calf stretches. Hold each side.",
            mapOf("gasm" to 35, "gasl" to 30, "sol" to 30, "pl" to 5), type = ExType.STRETCH, uni = true),
        ex("seed_st_figure_four", "Figure-four glute stretch", "On the back, cross one ankle over the other knee and pull that thigh in. Hold each side.",
            mapOf("gmax" to 40, "gmed" to 25, "tfl" to 10, "erec" to 10, "bf" to 10, "pect" to 5), type = ExType.STRETCH, uni = true),
        ex("seed_st_butterfly", "Butterfly stretch", "Sit with the soles together, knees out; lean forward slightly and let the knees drop. Stretches the adductors.",
            mapOf("addl" to 35, "addm" to 35, "grac" to 15, "pect" to 10, "sart" to 5), type = ExType.STRETCH),
    )

    /** starter exercises added with data version 3 */
    private val addedIn3 = setOf("seed_preacher", "seed_deadhang", "seed_zottman", "seed_y_raise", "seed_roman_chair", "seed_pressdown_bar",
        "seed_chinup", "seed_kickback", "seed_close_dip", "seed_pushup", "seed_diamond_pushup", "seed_leanin_lateral", "seed_db_ohp",
        "seed_cable_deadlift", "seed_wide_pulldown", "seed_neutral_pulldown", "seed_cable_row", "seed_cable_pullover")

    /** starter exercises added with data version 4: the warm-ups */
    private val addedIn4 = exercises.filter { it.type == ExType.WARMUP }.map { it.id }.toSet()
    /** starter exercises added with data version 5: the stretches */
    private val addedIn5 = exercises.filter { it.type == ExType.STRETCH }.map { it.id }.toSet()

    /**
     * Data saved before a version gets the starter exercises added since, once: those the user has neither
     * (same id) nor made themselves (same name). Deleted ones are not brought back later.
     */
    fun withNewStarters(list: List<Exercise>, fromVersion: Int): List<Exercise> {
        val added = (if (fromVersion < 3) addedIn3 else emptySet()) + (if (fromVersion < 4) addedIn4 else emptySet()) +
            (if (fromVersion < 5) addedIn5 else emptySet())
        if (added.isEmpty()) return list
        val names = list.map { it.name.trim().lowercase() }.toSet(); val ids = list.map { it.id }.toSet()
        return list + exercises.filter { it.id in added && it.id !in ids && it.name.lowercase() !in names }
    }

    private fun lift(id: String, reps: Int, weight: Double, sets: Int = 3) =
        RoutineItem(exerciseId = id, sets = List(sets) { SetPlan(reps, weight) })

    /** a warm-up or stretch as the routine editor adds it ([com.fitnesssupernova.engine.Warmups.item]) */
    private fun light(id: String) = com.fitnesssupernova.engine.Warmups.item(exercises.first { it.id == id })

    /** seconds held, logged as reps (dead hang) */
    private fun hold(id: String, seconds: Int, sets: Int = 3) = RoutineItem(exerciseId = id, sets = List(sets) { SetPlan(seconds, 0.0) })

    val routines = listOf(
        Routine("seed_r_arms", "Arm day", "Biceps, triceps and forearms: warm-ups, curls and presses, then stretches.", items = listOf(
            light("seed_wu_arm_pumps"), light("seed_wu_wrists"), light("seed_wu_shoulder_rot"),
            lift("seed_preacher", 10, 25.0), lift("seed_pressdown_bar", 12, 30.0), lift("seed_zottman", 10, 10.0),
            lift("seed_close_dip", 8, 0.0), lift("seed_kickback", 12, 10.0), lift("seed_diamond_pushup", 10, 0.0),
            light("seed_st_triceps"), light("seed_st_wrist"), light("seed_st_cross_body"))),
        Routine("seed_r_back", "Back day", "Lats, mid back and lower back: warm-ups, pulls and rows, then stretches.", items = listOf(
            light("seed_wu_cat_cow"), light("seed_wu_arm_swings"), light("seed_wu_shoulder_rot"),
            lift("seed_pullup", 6, 0.0), lift("seed_wide_pulldown", 10, 50.0), lift("seed_cable_row", 10, 45.0),
            lift("seed_neutral_pulldown", 10, 45.0), lift("seed_cable_pullover", 12, 25.0), lift("seed_cable_deadlift", 10, 50.0),
            light("seed_st_childs_pose"), light("seed_st_side_bend"), light("seed_st_cross_body"))),
        Routine("seed_r_legs", "Leg day", "Quads, hamstrings, glutes and calves: warm-ups, squats and hinges, then stretches.", items = listOf(
            light("seed_wu_leg_swings"), light("seed_wu_hip_opener"), light("seed_wu_air_squat"), light("seed_wu_bridge"),
            lift("seed_squat", 6, 80.0, 4), lift("seed_deadlift", 6, 90.0), lift("seed_lunge", 10, 12.0),
            lift("seed_legcurl", 10, 40.0), lift("seed_calf", 12, 40.0),
            light("seed_st_quad"), light("seed_st_forward_fold"), light("seed_st_figure_four"), light("seed_st_butterfly"), light("seed_st_calf"))),
        Routine("seed_r_grip", "Grip", "Hands and forearms: hangs, hammer curls and heavy holds, then stretches.", items = listOf(
            light("seed_wu_wrists"), light("seed_wu_arm_pumps"),
            hold("seed_deadhang", 30, 4), lift("seed_zottman", 10, 10.0), lift("seed_cable_deadlift", 8, 60.0),
            lift("seed_chinup", 6, 0.0),
            light("seed_st_wrist"), light("seed_st_triceps"))),
        Routine("seed_r_abs", "Abs", "Abs and obliques: warm-ups, leg raises and crunches, then stretches.", items = listOf(
            light("seed_wu_cat_cow"), light("seed_wu_twists"), light("seed_wu_dead_bug"),
            lift("seed_roman_chair", 12, 0.0, 4), lift("seed_crunch", 15, 20.0, 4),
            light("seed_st_cobra"), light("seed_st_side_bend"), light("seed_st_childs_pose"))),
    )

    /** data version 6 replaced every routine with [routines] */
    fun replaceRoutines(d: AppData, fromVersion: Int): AppData {
        if (fromVersion >= 6) return d
        val ids = routines.map { it.id }.toSet()
        return d.copy(routines = routines, weekPlan = d.weekPlan.map { if (it == null || it == PLAN_REST || it in ids) it else null })
    }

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
