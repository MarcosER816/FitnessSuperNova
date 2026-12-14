package com.fitnesssupernova.data

/**
 * Muscle names from older versions and loose names from imports, mapped onto the catalogue.
 * A name that covers several catalogue muscles (e.g. "quads") splits its share between them.
 */
object MuscleAliases {
    /** ids used by the first version of the app (ellipsoid model) */
    val legacy: Map<String, List<String>> = mapOf(
        "neck" to listOf("scm", "splc"),
        "traps_upper" to listOf("trapu"),
        "traps_mid" to listOf("trapm"),
        "traps_low" to listOf("trapl"),
        "pec_upper" to listOf("pecc"),
        "pec_mid" to listOf("pecs"),
        "pec_lower" to listOf("pecs"),
        "serratus" to listOf("serr"),
        "delt_front" to listOf("dela"),
        "delt_side" to listOf("dell"),
        "delt_rear" to listOf("delp"),
        "rotator_cuff" to listOf("infra", "supra", "termin"),
        "lats" to listOf("lat"),
        "teres_major" to listOf("termaj"),
        "rhomboids" to listOf("rhomb"),
        "erectors" to listOf("erec"),
        "lower_back" to listOf("erec"),
        "biceps" to listOf("bic"),
        "brachialis" to listOf("brach"),
        "triceps" to listOf("trilong", "trilat", "trimed"),
        "brachioradialis" to listOf("brad"),
        "forearm_flex" to listOf("fcr", "fds", "fcu"),
        "forearm_ext" to listOf("ecrl", "extd", "ecu"),
        "abs" to listOf("rect"),
        "obliques" to listOf("eobl", "iobl"),
        "transverse" to listOf("iobl"),
        "glute_max" to listOf("gmax"),
        "glute_med" to listOf("gmed"),
        "glute_min" to listOf("gmed"),
        "hip_flexors" to listOf("rf", "tfl", "sart"),
        "quads" to listOf("rf", "vl", "vm", "vi"),
        "adductors" to listOf("addl", "addm", "grac", "pect"),
        "hamstrings" to listOf("bf", "st", "sm"),
        "calves" to listOf("gasm", "gasl"),
        "soleus" to listOf("sol"),
        "tibialis" to listOf("ta"),
    )

    /** Catalogue ids a name stands for: an id, a full name, a legacy id or a common name (may be several). */
    fun resolve(key: String): List<String> {
        val k = key.trim().lowercase()
        if (k.isEmpty()) return emptyList()
        MuscleCatalog.get(k)?.let { return listOf(it.id) }
        MuscleCatalog.muscles.firstOrNull { it.name.lowercase() == k }?.let { return listOf(it.id) }
        val norm = k.replace(' ', '_').replace('-', '_')
        legacy[norm]?.let { return it }
        val bySub = MuscleCatalog.muscles.filter { m -> m.subNames.any { it.lowercase() == k } }.map { it.id }
        if (bySub.isNotEmpty()) return bySub
        // plural/singular slack: "lat" vs "lats", "glute" vs "glutes"
        val alt = if (k.endsWith("s")) k.dropLast(1) else k + "s"
        return MuscleCatalog.muscles.filter { m -> m.subNames.any { it.lowercase() == alt } }.map { it.id }
    }

    /** Splits a whole-number share between several ids; the remainder goes to the first ones. */
    fun split(share: Int, ids: List<String>): Map<String, Int> {
        if (ids.isEmpty()) return emptyMap()
        val base = share / ids.size
        var rest = share - base * ids.size
        return ids.associateWith { base + if (rest-- > 0) 1 else 0 }
    }
}

/** Brings data saved with older muscle ids onto the current catalogue. */
object Migration {
    fun needed(d: AppData): Boolean =
        d.exercises.any { e -> e.strain.keys.any { MuscleCatalog.get(it) == null } } ||
            d.muscles.keys.any { MuscleCatalog.get(it) == null } ||
            d.injuries.keys.any { MuscleCatalog.get(it) == null } ||
            d.sessions.any { s -> s.strain.keys.any { MuscleCatalog.get(it) == null } }

    fun migrate(d: AppData): AppData {
        if (!needed(d)) return d
        fun ids(k: String) = if (MuscleCatalog.get(k) != null) listOf(k) else MuscleAliases.legacy[k] ?: emptyList()

        fun shares(m: Map<String, Int>): Map<String, Int> {
            val out = LinkedHashMap<String, Int>()
            m.forEach { (k, v) -> MuscleAliases.split(v, ids(k)).forEach { (id, s) -> out[id] = (out[id] ?: 0) + s } }
            return out.filterValues { it > 0 }
        }
        /** amounts (strain) are divided between the new muscles; ratios and set counts are copied */
        fun doubles(m: Map<String, Double>, divide: Boolean): Map<String, Double> {
            val out = LinkedHashMap<String, Double>()
            m.forEach { (k, v) ->
                val list = ids(k)
                list.forEach { id -> out[id] = (out[id] ?: 0.0) + if (divide) v / list.size else v }
            }
            return out
        }
        val muscles = LinkedHashMap<String, MuscleRecord>()
        d.muscles.forEach { (k, r) ->
            val list = ids(k)
            list.forEach { id -> if (id !in muscles || MuscleCatalog.get(k) != null) muscles[id] = r.copy(baseline = r.baseline / list.size) }
        }
        val injuries = LinkedHashMap<String, Severity>()
        d.injuries.forEach { (k, s) -> ids(k).forEach { id -> if ((injuries[id]?.ordinal ?: -1) < s.ordinal) injuries[id] = s } }
        return d.copy(
            exercises = d.exercises.map { it.copy(strain = shares(it.strain)) },
            sessions = d.sessions.map { s ->
                s.copy(strain = doubles(s.strain, true), load = doubles(s.load, false), effSets = doubles(s.effSets, false))
            },
            muscles = muscles,
            injuries = injuries,
        )
    }
}
