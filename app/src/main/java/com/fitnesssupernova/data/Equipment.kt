package com.fitnesssupernova.data

import kotlinx.serialization.Serializable

/**
 * A piece of the user's own equipment: a kind ([Gear.kinds]) and its settings (missing ones use the kind's defaults).
 * Movements pick which piece they use for each of their props ([Movement.gear]), so two cable stations or two
 * benches can be set up differently.
 */
@Serializable
data class Equipment(
    val id: String,
    val name: String,
    val kind: String,
    val settings: Map<String, Double> = emptyMap(),
) {
    operator fun get(key: String): Double =
        settings[key] ?: Gear.kind(kind)?.settings?.firstOrNull { it.key == key }?.default ?: 0.0
    fun on(key: String) = get(key) >= .5
}

/**
 * Everything the baking and the strain model need to know about the equipment a movement uses:
 * where things are (heights, sizes) and how the logged weight turns into the load the body moves.
 * The defaults are the generic equipment drawn when the movement names no piece of the user's own.
 */
data class Rig(
    val benchTop: Double = .45,
    val seatTop: Double = .50,
    val barMin: Double = 2.25,
    val barWidth: Double = 1.5,
    val barbellLength: Double = 2.2,
    val plateRadius: Double = .225,
    val pulleyHigh: Double = 2.15,
    val pulleyLow: Double = .32,
    val pulleyMid: Double = 1.25,
    val crossWidth: Double = 2.0,
    val matLength: Double = 1.85,
    val matWidth: Double = .62,
    /** load = logged weight × [loadFactor] + [loadExtra] (dumbbells logged per hand, a 2:1 pulley, a bar not logged) */
    val loadFactor: Double = 1.0,
    val loadExtra: Double = 0.0,
) {
    /** what the body really moves for a logged [weight] (0 = body weight only, unless the bar itself is extra) */
    fun load(weight: Double): Double = if (weight <= 0 && loadExtra == 0.0) weight else weight.coerceAtLeast(0.0) * loadFactor + loadExtra

    /** the same rig without the load conversion: only what changes the geometry (used to key baked files) */
    val geometry: Rig get() = copy(loadFactor = 1.0, loadExtra = 0.0)
}

object Gear {
    class Setting(
        val key: String, val label: String, val unit: String, val default: Double,
        val min: Double = 0.0, val max: Double = 1.0, val step: Double = .01, val toggle: Boolean = false,
        /** short wording for summaries: a number's name, or a switch's on / off text */
        val short: String = label.lowercase(), val off: String = "",
    )

    /**
     * [step]: how much the logged weight goes up or down with this kind (plates, dumbbell pairs, a stack's plates);
     * null when it holds no weight (bench, bar, mat) and the exercise keeps the general step.
     */
    class Kind(val id: String, val label: String, val props: List<String>, val settings: List<Setting>, val help: String, val step: Double? = null)

    /** key of a piece's own weight step in [Equipment.settings] */
    const val STEP = "step"
    /** the steps offered when choosing one */
    val stepChoices = listOf(.5, 1.0, 1.25, 2.0, 2.5, 4.0, 5.0, 10.0)

    val kinds: List<Kind> = listOf(
        Kind("barbell", "Barbell", listOf("barbell", "barbell_back", "barbell_hips"), listOf(
            Setting("barKg", "Bar weight", "kg", 20.0, 0.0, 40.0, .5),
            Setting("barIncluded", "The weight I log includes the bar", "", 1.0, toggle = true, short = "bar in the logged weight", off = "bar added to the logged weight"),
            Setting("length", "Bar length", "m", 2.2, 1.2, 2.4, .05),
            Setting("plate", "Biggest plate diameter", "m", .45, .2, .45, .01, short = "plates"),
        ), "Olympic bar: 20 kg, 2.2 m. If you log only the plates, the bar's weight is added to the load.", step = 2.5),
        Kind("dumbbells", "Dumbbells", listOf("dumbbells", "dumbbell"), listOf(
            Setting("perHand", "The weight I log is per dumbbell", "", 1.0, toggle = true, short = "logged per dumbbell", off = "logged for both"),
        ), "With two dumbbells, logging 20 kg per dumbbell means the body moves 40 kg.", step = 2.0),
        Kind("bench", "Bench / seat", listOf("bench"), listOf(
            Setting("height", "Pad height", "m", .45, .3, .8, .01),
        ), "Lying movements rest the back on the pad; seated ones the hips."),
        Kind("bar", "Pull-up bar", listOf("bar"), listOf(
            Setting("height", "Bar height", "m", 2.25, 1.6, 3.0, .05),
            Setting("width", "Bar width", "m", 1.5, .8, 2.2, .05),
        ), "If the feet would reach the floor in a pull-up, the bar is drawn higher."),
        Kind("cable", "Cable station", listOf("cable_low", "cable_high", "cable_mid", "cable_one"), listOf(
            Setting("high", "High pulley height", "m", 2.15, 1.6, 2.6, .05, short = "high pulley"),
            Setting("mid", "Middle pulley height", "m", 1.25, .8, 1.7, .05, short = "middle pulley"),
            Setting("low", "Low pulley height", "m", .32, .05, 1.0, .01, short = "low pulley"),
            Setting("ratio", "Pulley ratio (2 = 2:1)", ":1", 1.0, 1.0, 4.0, 1.0, short = "ratio"),
        ), "A 2:1 pulley makes the stack feel half as heavy: logging 40 kg loads the body with 20 kg.", step = 5.0),
        Kind("crossover", "Cable crossover", listOf("crossover_low", "crossover_high"), listOf(
            Setting("high", "High pulley height", "m", 2.15, 1.6, 2.6, .05, short = "high pulley"),
            Setting("low", "Low pulley height", "m", .32, .05, 1.0, .01, short = "low pulley"),
            Setting("width", "Distance between the columns", "m", 2.0, 1.2, 3.6, .05, short = "columns"),
            Setting("ratio", "Pulley ratio (2 = 2:1)", ":1", 1.0, 1.0, 4.0, 1.0, short = "ratio"),
            Setting("perSide", "The weight I log is per side", "", 1.0, toggle = true, short = "logged per side", off = "logged for both sides"),
        ), "Two columns, a handle in each hand. Logging per side means both stacks count.", step = 5.0),
        Kind("machine", "Weight machine", listOf("leg_press", "leg_extension", "leg_curl", "machine_handles"), emptyList(),
            "Leg press, leg extension, leg curl and lever machines: set how much each step of the stack or the plates adds.", step = 5.0),
        Kind("kettlebell", "Kettlebell / single weight", listOf("kettlebell"), emptyList(),
            "One weight held in both hands (goblet squat, swings).", step = 4.0),
        Kind("mat", "Mat", listOf("mat"), listOf(
            Setting("length", "Length", "m", 1.85, 1.0, 2.2, .05),
            Setting("width", "Width", "m", .62, .4, 1.2, .02),
        ), ""),
    )

    fun kind(id: String) = kinds.firstOrNull { it.id == id }

    /**
     * How much an exercise's weight goes up or down: the step of the first weight-holding equipment its movement uses
     * (the user's own piece if it has one, else the step set for that kind in Settings, else the kind's usual one);
     * exercises with none (body weight, no movement) use the general [Prefs.weightStep].
     */
    fun weightStep(m: Movement?, equipment: List<Equipment>, prefs: Prefs): Double {
        for (prop in m?.props.orEmpty()) {
            val kind = kindFor(prop) ?: continue
            val usual = kind.step ?: continue
            val piece = m!!.gear[prop]?.let { id -> equipment.firstOrNull { it.id == id && it.kind == kind.id } }
            return (piece?.settings?.get(STEP) ?: prefs.gearSteps[kind.id] ?: usual).takeIf { it > 0 } ?: usual
        }
        return prefs.weightStep
    }

    /** [w] one [step] up, landing on a multiple of the step (12.5 with steps of 2 → 14) */
    fun stepUp(w: Double, step: Double): Double {
        if (step <= 0) return w
        val q = kotlin.math.floor(w / step + 1e-6) + 1
        return Math.round(q * step * 1000) / 1000.0
    }

    /** [w] one [step] down, landing on a multiple of the step, never below 0 */
    fun stepDown(w: Double, step: Double): Double {
        if (step <= 0) return w
        val q = kotlin.math.ceil(w / step - 1e-6) - 1
        return (Math.round(q * step * 1000) / 1000.0).coerceAtLeast(0.0)
    }

    /** the equipment kind that sets an exercise's weight step (null: the general one) */
    fun stepKind(m: Movement?): Kind? = m?.props?.firstNotNullOfOrNull { prop -> kindFor(prop)?.takeIf { it.step != null } }

    /** the kind of equipment a movement prop is drawn as (null: none can be set up) */
    fun kindFor(prop: String) = kinds.firstOrNull { prop in it.props }

    /** The rig of a movement: its props, each with the user's piece of equipment it names (or the generic one). */
    fun rig(m: Movement?, equipment: List<Equipment>): Rig {
        if (m == null) return Rig()
        var r = Rig()
        for (prop in m.props) {
            val kind = kindFor(prop) ?: continue
            val e = m.gear[prop]?.let { id -> equipment.firstOrNull { it.id == id && it.kind == kind.id } } ?: continue
            r = when (kind.id) {
                "barbell" -> r.copy(
                    barbellLength = e["length"], plateRadius = e["plate"] / 2,
                    loadExtra = r.loadExtra + if (e.on("barIncluded")) 0.0 else e["barKg"],
                )
                "dumbbells" -> if (prop == "dumbbells" && e.on("perHand")) r.copy(loadFactor = r.loadFactor * 2) else r
                "bench" -> r.copy(benchTop = e["height"], seatTop = e["height"])
                "bar" -> r.copy(barMin = e["height"], barWidth = e["width"])
                "cable" -> r.copy(pulleyHigh = e["high"], pulleyLow = e["low"], pulleyMid = e["mid"], loadFactor = r.loadFactor / e["ratio"].coerceAtLeast(1.0))
                "crossover" -> r.copy(
                    pulleyHigh = e["high"], pulleyLow = e["low"], crossWidth = e["width"],
                    loadFactor = r.loadFactor / e["ratio"].coerceAtLeast(1.0) * (if (e.on("perSide")) 2.0 else 1.0),
                )
                "mat" -> r.copy(matLength = e["length"], matWidth = e["width"])
                else -> r
            }
        }
        return r
    }

    /** what the piece does to the logged weight, e.g. "40 kg logged = 20 kg moved"; null when nothing changes */
    fun example(e: Equipment): String? {
        val r = rig(Movement(props = kind(e.kind)?.props?.take(1) ?: return null, gear = kind(e.kind)!!.props.take(1).associateWith { e.id }), listOf(e))
        val w = if (e.kind == "barbell") 60.0 else 20.0
        val l = r.load(w)
        return if (kotlin.math.abs(l - w) < 1e-9) null else "${fmt(w)} kg logged = ${fmt(l)} kg moved"
    }

    /** short description of a piece's settings, e.g. "20 kg bar, not logged · 2.2 m" */
    fun summary(e: Equipment): String {
        val k = kind(e.kind) ?: return e.kind
        return (k.settings.map { s ->
            if (s.toggle) (if (e.on(s.key)) s.short else s.off)
            else "${s.short} ${fmt(e[s.key])}${if (s.unit == ":1") ":1" else " " + s.unit}"
        } + listOfNotNull(e.settings[STEP]?.let { "steps of ${fmt(it)} kg" })).joinToString(" · ").ifEmpty { "standard" }
    }

    fun fmt(v: Double): String = if (v == Math.rint(v)) v.toLong().toString() else "%.2f".format(java.util.Locale.ROOT, v).trimEnd('0').trimEnd('.')
}
