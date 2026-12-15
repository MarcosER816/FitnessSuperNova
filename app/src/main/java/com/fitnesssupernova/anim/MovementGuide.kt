package com.fitnesssupernova.anim

import com.fitnesssupernova.data.AppJson
import com.fitnesssupernova.data.Movement
import com.fitnesssupernova.data.SUPPORT_BENCH
import com.fitnesssupernova.data.SUPPORT_DIP
import com.fitnesssupernova.data.SUPPORT_FEET
import com.fitnesssupernova.data.SUPPORT_FLOOR
import com.fitnesssupernova.data.SUPPORT_HANG
import com.fitnesssupernova.data.SUPPORT_KNEES
import com.fitnesssupernova.data.SUPPORT_SEAT
import com.fitnesssupernova.data.SUPPORT_UPPER_BACK
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlin.math.roundToInt

/**
 * How an LLM (or a person) writes a movement: a guide generated from the skeleton, the supports and the
 * equipment the app really has, and a checker that turns its answer into a valid [Movement].
 */
object MovementGuide {
    /** joints that exist on both sides (add L / R for one side) */
    val SIDED = setOf("shoulder", "elbow", "wrist", "girdle", "hip", "knee", "ankle")
    private const val MAX_POSES = 8

    private val supports = linkedMapOf(
        SUPPORT_FEET to "standing (default). The app keeps the body balanced over the feet by itself: bend the hips and the chest goes forward while the hips go back. Feet on the floor stay flat; ankle x > 0 lifts the heels. Do not use \"body\" when standing.",
        SUPPORT_BENCH to "on a bench pad, set by \"body\" x: -90 = lying flat on the back (bench press), 90 = face down (lying leg curl); -45 = incline bench (incline press, leg press), 0 = upright with a back rest (seated shoulder press), -105 = decline, 45 = chest-supported on an incline bench (face down, standing on the feet: hip x ~45 keeps the legs straight down). Flat: the back rests on the pad (45 cm); at an angle the hips sit on the seat (bend hip x ~90 for upright, ~45 for incline) and the back pad follows the trunk. Add the \"bench\" prop to draw it.",
        SUPPORT_SEAT to "sitting on a seat (seat top 50 cm): bend hip x ~90 and knee x ~90. Add the \"bench\" prop to draw the seat.",
        SUPPORT_FLOOR to "on the floor (push-up, plank, side plank, crunch). Tilt the body with \"body\": 90 = face down, -90 = on the back; a push-up is about body x 70-85. The app then lets the body settle like a solid object: it tips toward its centre of mass until it rests on two or three points (hands or forearms and toes), so the tilt needs to be only roughly right.",
        SUPPORT_KNEES to "kneeling: the shins lie on the floor and stay there, the knees on one spot. Bend the knees ~90 (knee x 90-100) and point the toes back (ankle x ~40); bending the hips (hip x) and the back (waist x, chest x) then brings the trunk forward and down, as in a cable crunch. Do not use \"body\".",
        SUPPORT_DIP to "dips: the hands press down on two parallel bars at the sides of the hips, arms holding the body up; bending the elbows lowers the body between the bars. Start with the arms straight down (elbow x ~5, elbow y 90 so the palms face in), bend the knees (knee x ~60) so the feet stay off the floor, lean forward a little (waist x 10-20). Add the \"dip_bars\" prop.",
        SUPPORT_UPPER_BACK to "upper back on the edge of a bench, feet flat on the floor (hip thrust, bench glute bridge): the app turns the body so the shoulder blades rest on the bench. Pose only the legs: bottom = hip x ~80, knee x ~110; top = hip x ~0, knee x ~90 (thighs and trunk in one line). Do not use \"body\". Add the \"bench\" prop and usually \"barbell_hips\".",
        SUPPORT_HANG to "hanging from a bar by the hands: the hands stay on the bar, so bending the elbows lifts the body. Start with the arms overhead (shoulder z ~165). Add the \"bar\" prop.",
    )

    private val propNotes = mapOf(
        "barbell" to "a 2 m bar held between the two hands",
        "barbell_back" to "a bar resting across the upper back (back squat); raise the arms to hold it (shoulder z ~75, elbow x ~110)",
        "dumbbells" to "one dumbbell in each hand",
        "dumbbell" to "one dumbbell in the left hand only (one-arm exercises: move the left arm)",
        "bench" to "a bench under the back (support bench, also inclined or upright with a back pad), a seat under the hips (support seat), across the shoulder blades (support upper_back), or, standing, a bench under the right hand, or under the toes of a foot raised behind (Bulgarian split squat: hip of that leg x -15..-25, knee x 80-110, ankle x ~40)",
        "mat" to "a floor mat",
        "bar" to "a pull-up bar (put at the hands with support hang)",
        "cable_low" to "a cable column in front of the body with its pulley at shin height; the cable pulls the hands (one handle between them) toward it",
        "cable_high" to "a cable column in front of the body with its pulley overhead; the cable pulls the hands toward it",
        "crossover_low" to "two low pulleys, one on each side; each hand pulls its own cable",
        "crossover_high" to "two high pulleys, one on each side; each hand pulls its own cable",
        "cable_mid" to "a cable column in front of the body with its pulley at chest height (face pull, standing cable row, cable chest press)",
        "cable_one" to "one cable handle in the left hand (one-arm cable exercises: move the left arm). The pulley is put where the cable points at the start of the rep: the hand moves away from it from pose 1 to pose 2 (a cable lateral raise starting with the hand low in front of the body gets a low pulley on the other side)",
        "kettlebell" to "one weight held by both hands: a kettlebell (swing) or a single dumbbell held at the chest (goblet squat)",
        "barbell_hips" to "a barbell resting across the front of the hips (hip thrust, glute bridge)",
        "dip_bars" to "two parallel bars at the hands (support dip)",
        "leg_press" to "a leg press: the feet push a platform on rails. Sit with support bench and \"body\" x -45 (back on the pad); pose 1 = knees bent (hip x ~110, knee x ~100), pose 2 = legs pushed out (knee x ~10). The platform follows the feet; the weight resists the way they move.",
        "leg_extension" to "a pad on the front of the lower shins (support seat or bench at 0, hip x ~90; pose 1 knee x ~90, pose 2 knee x ~5)",
        "leg_curl" to "a pad behind the lower shins: lying (support bench, body x 90) or seated (support seat). Pose 1 legs straight, pose 2 knee x ~110",
        "arm_rest" to "a preacher pad (arm rest) mounted on the low cable column, set under the upper arms where they are in pose 1 (preacher curl: shoulder x ~40, then bend the elbows); use it with cable_low, or alone with dumbbells",
        "roman_chair" to "a captain's chair: forearm pads with handles and a back pad (support dip, shoulder x ~5, elbow x 90, elbow y 90); raise the legs with hip x",
        "bike" to "a bike (road or stationary): support seat; the saddle is set so the feet clear the floor, the cranks follow the feet and the handlebar goes to the hands. Use 4 poses for one pedal turn",
        "machine_handles" to "a machine's handles in the hands, on levers (chest press, pec deck, machine shoulder press, rear delt machine): the weight resists the way the hands move from pose 1 to pose 2",
    )

    /** The full instructions, for any LLM prompt that asks for a movement. */
    fun guide(): String = buildString {
        appendLine("## How to write the 3D movement (\"movement\")")
        appendLine("The app animates the exercise on a 3D anatomy figure and works out each muscle's strain from this movement and the weight, so make it accurate.")
        appendLine("Write it as key poses (joint angles in degrees). The app eases from each pose to the next in a loop (last pose back to the first), keeps the body balanced or resting on its support, and draws the equipment.")
        appendLine()
        appendLine("Rest pose (all angles 0): standing upright, facing forward, arms hanging at the sides with the palms facing forward, legs straight, feet flat. A pose lists only what differs from rest. Left/right are the figure's own.")
        appendLine()
        appendLine("Format:")
        appendLine("""{"keys": [ {pose 1}, {pose 2} ], "moves": [1.0, 1.8], "holds": [0.2, 0.4], "support": "feet", "props": ["dumbbells"], "viewYaw": 0.6}""")
        appendLine("- keys: 1 to $MAX_POSES poses. A pose is {\"<joint>\": {\"<axis>\": degrees}}. A joint name moves both sides; add L or R for one side (\"elbowL\"), which overrides the both-sides value.")
        appendLine("- moves: seconds from each pose to the next (the last one is back to pose 1), one per pose. Lifting about 1 s, lowering about 1.5-2 s.")
        appendLine("- holds: seconds of pause at each pose, one per pose (0.1-0.5 s at the top or bottom of a rep).")
        appendLine("- support: one of ${supports.keys.joinToString { "\"$it\"" }}.")
        appendLine("- props: equipment, any of ${Props.labels.keys.joinToString { "\"$it\"" }} (or none). It is where the weight is: the strain is worked out from how it moves.")
        appendLine("- seconds (optional): length of one rep when moves are not given.")
        appendLine("- viewYaw: camera angle in radians: 0 front, 0.6 three-quarter, 1.25 side (squats, hinges, rows, lying presses), 3.14 back.")
        appendLine()
        appendLine("Joints (axis: meaning, range in degrees):")
        Skeleton.joints.forEach { (k, jt) ->
            append("- $k${if (k in SIDED) " (L/R)" else ""}: ")
            appendLine(jt.dofs.joinToString("; ") { "${it.axis} ${it.label} ${it.min.roundToInt()}..${it.max.roundToInt()}" })
        }
        appendLine("- body: x tilts the whole body forward (90 = face down, -90 = lying on the back, -120..120), z rolls it onto a side (z > 0 = left side down, e.g. a side plank on the left forearm is z ~75 with shoulderL z ~85, elbowL x ~90). Only with support bench, floor or seat.")
        appendLine()
        appendLine("Supports:")
        supports.forEach { (k, v) -> appendLine("- $k: $v") }
        appendLine()
        appendLine("Equipment:")
        Props.labels.keys.forEach { k -> appendLine("- $k: ${propNotes[k] ?: Props.labels[k]}") }
        appendLine()
        appendLine("Tips:")
        appendLine("- Pose 1 = the start of a rep, pose 2 = the other end. Add poses between only when the path is not a straight blend. Cyclic movements (walking, running, cycling) use 4 poses, no holds.")
        appendLine("- shoulder x raises the arm forward (90 = pointing forward, 180 = overhead); shoulder z raises it sideways (90 = horizontal); elbow x 0 = straight, 145 = fully bent; knee x bends the knee; hip x raises the thigh forward (a deep squat is hip x ~100, knee x ~115); waist x and chest x bend the spine forward.")
        appendLine("- shoulder y > 0 turns the upper arm outward (external rotation): with the arm out to the side and the elbow bent, the forearm points up (back squat bar, face pull); y < 0 points it down/forward.")
        appendLine("- wrist x > 0 bends the hand toward the palm, < 0 toward the back of the hand (bar resting in the palm overhead, push-up).")
        appendLine("- Grip (elbow y): barbell overhand (bench, press, deadlift, row, pull-up, pushdown) = 180; underhand (curl, chin-up) = 0; neutral / hammer (dumbbell rows, hammer curl, lateral raise, ropes) = 90. Hands on a bar, dumbbell or handle close around it by themselves.")
        appendLine("- Hip hinge (deadlift, rows): hip x 50-85, knee x 25, waist x 20-25; arms hanging straight down then need shoulder x about equal to the trunk's forward lean (60-70).")
        appendLine("- Lying on the back (body x -90): shoulder x 90 points the arms at the ceiling. Face down on the floor (body x 70-85): shoulder x 45-75 puts the hands on the floor under the shoulders.")
        appendLine("- Machines (leg_press, leg_extension, leg_curl, machine_handles) and the one-hand cable resist the way their pad or handle moves from pose 1 to pose 2, so make pose 1 the start (muscle long) and pose 2 the end of the push or pull.")
        appendLine("- One-arm or one-leg exercises: move the left side; the weight props for one hand (dumbbell, cable_one) are in the left hand.")
        appendLine("- Stay inside the ranges; values outside are clipped. Unknown joints, axes, supports or props are ignored.")
        appendLine()
        appendLine("Examples:")
        for (name in listOf("Biceps curl", "Squat", "Bench press", "Pull-up", "Triceps pushdown", "Leg press", "Hip thrust")) {
            val m = Presets.all[name] ?: continue
            appendLine("$name: ${compact(m)}")
        }
    }

    /** a movement as one line of JSON, without the preset name */
    fun compact(m: Movement): String {
        val o = AppJson.encodeToJsonElement(Movement.serializer(), m.copy(preset = null)) as JsonObject
        val keep = JsonObject(o.filterKeys { it != "preset" && it != "gear" && !(it == "viewYaw" && o[it] is kotlinx.serialization.json.JsonNull) })
        return kotlinx.serialization.json.Json.encodeToString(JsonElement.serializer(), keep)
    }

    class Checked(val movement: Movement, val notes: List<String>)

    /**
     * Turns a movement written by an LLM into a valid one: unknown joints, axes, supports and props are dropped,
     * angles clipped to their range, timings matched to the poses. Every change is listed in [Checked.notes].
     * Accepts the movement itself, {"movement": …}, or an exercise that has one. Throws IllegalArgumentException when no poses are found.
     */
    fun check(el: JsonElement): Checked {
        val notes = ArrayList<String>()
        var o = el as? JsonObject ?: (el as? JsonArray)?.firstOrNull() as? JsonObject ?: throw IllegalArgumentException("Expected a JSON object with \"keys\"")
        (o["movement"] as? JsonObject)?.let { o = it }
        val keysEl = (o["keys"] ?: o["poses"]) as? JsonArray ?: throw IllegalArgumentException("The movement has no \"keys\" (list of poses)")
        val keys = ArrayList<Map<String, Map<String, Float>>>()
        for (pe in keysEl.take(MAX_POSES)) {
            val po = pe as? JsonObject ?: continue
            val pose = LinkedHashMap<String, Map<String, Float>>()
            for ((jk, je) in po) {
                val joint = jk.trim()
                val base = when {
                    joint == "body" -> "body"
                    Skeleton.joints.containsKey(joint) -> joint
                    joint.length > 1 && joint.last() in "LR" && joint.dropLast(1) in SIDED -> joint.dropLast(1)
                    else -> null
                }
                if (base == null) { notes += "ignored unknown joint \"$joint\""; continue }
                val axes = je as? JsonObject ?: (je as? JsonPrimitive)?.let { JsonObject(mapOf("x" to it)) } ?: continue
                val out = LinkedHashMap<String, Float>()
                for ((ak, av) in axes) {
                    val v = (av as? JsonPrimitive)?.floatOrNull ?: continue
                    val (lo, hi) = if (base == "body") -120f to 120f
                    else Skeleton.joints.getValue(base).dofs.firstOrNull { it.axis.toString() == ak.lowercase() }?.let { it.min to it.max }
                        ?: run { notes += "ignored axis \"$ak\" of $joint"; null }
                        ?: continue
                    val c = v.coerceIn(lo, hi)
                    if (c != v) notes += "$joint $ak ${v.roundToInt()}° clipped to ${c.roundToInt()}°"
                    out[ak.lowercase()] = c
                }
                if (out.isNotEmpty()) pose[joint] = out
            }
            keys += pose
        }
        if (keysEl.size > MAX_POSES) notes += "kept the first $MAX_POSES poses"
        if (keys.isEmpty()) throw IllegalArgumentException("The movement has no poses")
        fun floats(k: String) = (o[k] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull?.toFloat() }
        val n = keys.size
        val seconds = ((o["seconds"] as? JsonPrimitive)?.floatOrNull ?: (1.2f * n)).coerceIn(.4f, 30f)
        val moves = floats("moves")?.takeIf { it.isNotEmpty() }?.let { l -> List(n) { (l.getOrNull(it) ?: seconds / n).coerceIn(.2f, 6f) } } ?: emptyList()
        val holds = floats("holds")?.takeIf { it.isNotEmpty() }?.let { l -> List(n) { (l.getOrNull(it) ?: 0f).coerceIn(0f, 3f) } } ?: emptyList()
        val support = (o["support"] as? JsonPrimitive)?.content?.lowercase()?.trim()
            ?.let { s -> if (s in supports) s else { notes += "unknown support \"$s\", standing instead"; SUPPORT_FEET } } ?: SUPPORT_FEET
        val props = (o["props"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content?.trim() }?.filter { p ->
            (p in Props.labels).also { ok -> if (!ok) notes += "ignored unknown equipment \"$p\"" }
        }?.distinct() ?: emptyList()
        if (support != SUPPORT_BENCH && support != SUPPORT_FLOOR && support != SUPPORT_SEAT && keys.any { "body" in it }) notes += "\"body\" tilt is only used lying, seated or on the floor"
        if (support == SUPPORT_HANG && "bar" !in props) notes += "tip: add the \"bar\" prop to see the bar"
        if (support == SUPPORT_DIP && "dip_bars" !in props) notes += "tip: add the \"dip_bars\" prop to see the bars"
        if (support == SUPPORT_UPPER_BACK && "bench" !in props) notes += "tip: add the \"bench\" prop to see the bench"
        if (support == SUPPORT_UPPER_BACK && keys.any { "body" in it }) notes += "\"body\" is not used with upper_back: the app turns the body itself"
        val machines = listOf("leg_press", "leg_extension", "leg_curl", "machine_handles", "cable_one").filter { it in props }
        if (machines.isNotEmpty() && keys.size < 2) notes += "${machines.first()} needs 2 poses: it resists the way the body moves from pose 1 to pose 2"
        if (props.none { it in Props.loadProps } && support !in listOf(SUPPORT_HANG, SUPPORT_DIP, SUPPORT_FLOOR, SUPPORT_UPPER_BACK, SUPPORT_KNEES)
            && keys.size > 1) notes += "tip: no weight equipment, so the strain counts only the body's own weight"
        val yaw = (o["viewYaw"] as? JsonPrimitive)?.floatOrNull?.coerceIn(-3.2f, 3.2f)
        return Checked(Movement(keys, seconds, support, props, holds, moves, yaw), notes)
    }

    fun check(text: String): Checked {
        val t = text.trim().removePrefix("```json").removePrefix("```JSON").removePrefix("```").removeSuffix("```").trim()
        val el = try { AppJson.parseToJsonElement(t) } catch (e: Exception) { throw IllegalArgumentException("That is not valid JSON: ${e.message?.take(120)}") }
        return check(el)
    }
}
