package com.fitnesssupernova.data

import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.engine.fmt1
import com.fitnesssupernova.engine.fmtW
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Human-readable JSON for sharing exercises and routines, plus LLM prompts that produce it. */
object Transfer {
    class ImportError(msg: String) : Exception(msg)

    // ---------- exercises ----------
    fun exerciseToJson(e: Exercise): String = AppJson.encodeToString(JsonElement.serializer(), buildJsonObject {
        put("name", e.name)
        put("description", e.desc)
        put("type", e.type.label)
        put("unilateral", e.unilateral)
        putJsonObject("muscles") { e.strain.forEach { (m, s) -> put(m, s) } }
        e.movement?.let { put("movement", AppJson.encodeToJsonElement(Movement.serializer(), it)) }
    })

    private fun stripFences(text: String): String {
        val t = text.trim()
        if (!t.startsWith("```")) return t
        return t.removePrefix("```json").removePrefix("```JSON").removePrefix("```").removeSuffix("```").trim()
    }

    private fun parse(text: String): JsonElement = try {
        AppJson.parseToJsonElement(stripFences(text))
    } catch (e: Exception) {
        throw ImportError("That is not valid JSON: ${e.message?.take(120)}")
    }

    private fun JsonObject.str(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { k -> (this[k] as? JsonPrimitive)?.takeIf { it.isString || it.content != "null" }?.content }

    private fun JsonObject.num(vararg keys: String): Double? =
        keys.firstNotNullOfOrNull { k -> (this[k] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.content.toDoubleOrNull() } }

    /** Parses one exercise or an array of them. Unknown muscles are reported, not silently dropped. */
    fun parseExercises(text: String): List<Exercise> {
        val root = parse(text)
        val objs = when (root) {
            is JsonArray -> root.map { it.jsonObject }
            is JsonObject -> if (root["exercises"] is JsonArray) root["exercises"]!!.jsonArray.map { it.jsonObject } else listOf(root)
            else -> throw ImportError("Expected a JSON object")
        }
        return objs.map { o ->
            val name = o.str("name") ?: throw ImportError("Exercise without a \"name\"")
            val type = ExType.parse(o.str("type"))
            val musclesEl = o["muscles"] ?: o["strain"] ?: throw ImportError("\"$name\" has no \"muscles\"")
            val strain = LinkedHashMap<String, Int>()
            val unknown = mutableListOf<String>()
            fun add(key: String, v: Double) {
                val ids = MuscleAliases.resolve(key)
                if (ids.isEmpty()) unknown += key
                else MuscleAliases.split(v.toInt().coerceIn(0, 100), ids).forEach { (id, s) -> strain[id] = (strain[id] ?: 0) + s }
            }
            when (musclesEl) {
                is JsonObject -> musclesEl.forEach { (k, v) -> add(k, v.jsonPrimitive.doubleOrNull ?: 0.0) }
                is JsonArray -> musclesEl.forEach { el ->
                    val mo = el.jsonObject
                    add(mo.str("id", "muscle", "name") ?: "", mo.num("share", "percent", "value") ?: 0.0)
                }
                else -> throw ImportError("\"muscles\" must be an object")
            }
            if (unknown.isNotEmpty()) throw ImportError("Unknown muscle(s) in \"$name\": ${unknown.joinToString()}")
            Exercise(
                id = newId(), name = name.trim(), desc = o.str("description", "desc") ?: "", type = type,
                strain = strain.mapValues { it.value.coerceIn(0, 100) }.filterValues { it > 0 },
                unilateral = (o["unilateral"] as? JsonPrimitive)?.booleanOrNull ?: false,
                // optional 3D movement; a malformed one is dropped rather than failing the import
                movement = o["movement"]?.let { runCatching { com.fitnesssupernova.anim.MovementGuide.check(it).movement }.getOrNull() },
            )
        }
    }

    /** the single catalogue muscle a name stands for, or null when unknown or ambiguous */
    fun resolveMuscle(key: String): String? = MuscleAliases.resolve(key).singleOrNull()

    fun catalogText(): String = buildString {
        MuscleCatalog.groups.forEach { g ->
            appendLine("${g.label}:")
            MuscleCatalog.inGroup(g).forEach { m ->
                append("  - ${m.id}: ${m.name}")
                if (m.subNames.isNotEmpty()) append(" (${m.subNames.joinToString()})")
                if (m.deep) append(" [deep]")
                appendLine()
            }
        }
    }

    fun exercisePrompt(existing: List<Exercise>): String = buildString {
        appendLine("You are helping me add exercises to my workout tracker app FITNESSSUPERNOVA.")
        appendLine("Write the exercise(s) I describe as JSON, using ONLY the muscle ids listed below.")
        appendLine()
        appendLine("Format (one object, or an array of objects):")
        appendLine("""{"name": "Incline dumbbell press", "description": "Short how-to.", "type": "Weights", "unilateral": false, "muscles": {"pecc": 35, "pecs": 15, "dela": 20, "trilat": 10, "trimed": 10, "trilong": 5, "serr": 5}}""")
        appendLine()
        appendLine("Rules:")
        appendLine("- \"type\" is \"Weights\", \"Cardio\" or \"Warm-up\" (light preparation: mobility, activation, done before the work sets) or \"Stretch\" (a held stretch, done after; its reps are seconds).")
        appendLine("- \"muscles\" maps muscle id -> share of the exercise's strain in percent (0-100). Shares should add up to about 100.")
        appendLine("- Muscles are listed head by head: split a muscle's share over its heads (e.g. quadriceps = rf, vl, vm, vi; triceps = trilong, trilat, trimed).")
        appendLine("- Muscles marked [deep] lie under others; include them when they work (e.g. vi in squats, brach in curls).")
        appendLine("- \"unilateral\" is true when the exercise is done one side at a time (e.g. one-arm row, lunges).")
        appendLine("- Names must be unique; these already exist: ${existing.joinToString { it.name }.ifEmpty { "(none)" }}.")
        appendLine("- Add a \"movement\" to every Weights exercise (and to cardio done on the spot), following the movement guide below.")
        appendLine("- Reply with the JSON only.")
        appendLine()
        appendLine("Muscle catalog:")
        append(catalogText())
        appendLine()
        append(com.fitnesssupernova.anim.MovementGuide.guide())
        appendLine()
        appendLine("Exercise(s) I want: <describe them here>")
    }

    /** Prompt asking an LLM for the movement of one exercise. */
    fun movementPrompt(ex: Exercise): String = buildString {
        appendLine("You are helping me animate an exercise in my workout tracker app FITNESSSUPERNOVA.")
        appendLine("Write the 3D movement of this exercise as JSON, following the guide below.")
        appendLine()
        appendLine("Exercise: ${ex.name}${if (ex.unilateral) " (one side at a time: move the left side)" else ""}")
        if (ex.desc.isNotBlank()) appendLine("Description: ${ex.desc}")
        val ms = ex.strain.entries.sortedByDescending { it.value }.take(6).joinToString { "${MuscleCatalog.name(it.key)} ${it.value}%" }
        if (ms.isNotEmpty()) appendLine("Muscles worked: $ms")
        appendLine()
        append(com.fitnesssupernova.anim.MovementGuide.guide())
        appendLine()
        appendLine("Reply with the movement JSON only (the object with \"keys\").")
        appendLine()
        appendLine("Anything special about how I do it: <optional>")
    }

    // ---------- routines ----------
    fun routineToJson(d: AppData, r: Routine): String = AppJson.encodeToString(JsonElement.serializer(), buildJsonObject {
        put("title", r.title)
        put("description", r.desc)
        putJsonArray("items") {
            r.items.forEach { it ->
                val ex = d.exercise(it.exerciseId) ?: return@forEach
                add(buildJsonObject {
                    put("exercise", ex.name)
                    if (ex.type == ExType.CARDIO) {
                        put("minutes", it.minutes); put("intensity", it.intensity)
                        it.kmh?.let { k -> put("kmh", k) }
                    } else putJsonArray("sets") {
                        it.sets.forEach { s -> add(buildJsonObject { put("reps", s.reps); put("weight", s.weight) }) }
                    }
                })
            }
        }
    })

    fun parseRoutine(d: AppData, text: String): Routine {
        val root = parse(text)
        val o = (root as? JsonObject)?.let { if (it["routine"] is JsonObject) it["routine"]!!.jsonObject else it }
            ?: throw ImportError("Expected a JSON object with \"title\" and \"items\"")
        val title = o.str("title", "name") ?: throw ImportError("Routine without a \"title\"")
        val itemsEl = o["items"] ?: o["exercises"] ?: throw ImportError("Routine has no \"items\"")
        val missing = mutableListOf<String>()
        val items = itemsEl.jsonArray.mapNotNull { el ->
            val io = el.jsonObject
            val exName = io.str("exercise", "name") ?: throw ImportError("An item has no \"exercise\"")
            val ex = d.exercises.firstOrNull { it.name.equals(exName.trim(), ignoreCase = true) }
            if (ex == null) { missing += exName; return@mapNotNull null }
            if (ex.type == ExType.CARDIO) RoutineItem(
                exerciseId = ex.id, sets = emptyList(),
                minutes = (io.num("minutes", "time") ?: 20.0).coerceIn(1.0, 600.0),
                intensity = (io.num("intensity") ?: 5.0).coerceIn(1.0, 10.0),
                kmh = io.num("kmh", "speed"),
            ) else {
                val setsEl = io["sets"]
                val sets = when (setsEl) {
                    is JsonArray -> setsEl.map { s ->
                        val so = s.jsonObject
                        SetPlan((so.num("reps") ?: 10.0).toInt().coerceIn(1, 100), (so.num("weight", "kg") ?: 0.0).coerceAtLeast(0.0))
                    }
                    is JsonPrimitive -> List(setsEl.intOrNull ?: 3) {
                        SetPlan((io.num("reps") ?: 10.0).toInt().coerceIn(1, 100), (io.num("weight", "kg") ?: 0.0).coerceAtLeast(0.0))
                    }
                    else -> listOf(SetPlan())
                }.take(5).ifEmpty { listOf(SetPlan()) }
                RoutineItem(exerciseId = ex.id, sets = sets)
            }
        }
        if (missing.isNotEmpty()) throw ImportError("Unknown exercise(s): ${missing.joinToString()}. Create or import them first.")
        return Routine(id = newId(), title = title.trim(), desc = o.str("description", "desc") ?: "", items = items)
    }

    fun routinePrompt(d: AppData): String = buildString {
        appendLine("You are helping me plan a workout routine for my tracker app FITNESSSUPERNOVA.")
        appendLine("Write ONE routine as JSON using ONLY exercises from my list (match names exactly).")
        appendLine()
        appendLine("Format:")
        appendLine("""{"title": "Upper A", "description": "Short note.", "items": [{"exercise": "Bench press", "sets": [{"reps": 8, "weight": 60}, {"reps": 8, "weight": 60}]}, {"exercise": "Running", "minutes": 20, "intensity": 6, "kmh": 9}]}""")
        appendLine()
        appendLine("Rules:")
        appendLine("- Weights exercises have 1 to 5 sets, each with reps and weight in kg (0 = bodyweight).")
        appendLine("- Warm-ups go first (1-2 easy sets, weight 0); stretches go last, their reps are the seconds held (20-60), weight 0.")
        appendLine("- Cardio exercises have minutes and mean intensity on a 1-10 scale; kmh is optional.")
        appendLine("- Aim for 10-20 effective sets per muscle per week across all my routines.")
        appendLine("- The title must be unique; existing routines: ${d.routines.joinToString { it.title }.ifEmpty { "(none)" }}.")
        appendLine("- Reply with the JSON only.")
        appendLine()
        appendLine("My exercises (with my last performance):")
        d.exercises.forEach { ex ->
            append("- ${ex.name} [${ex.type.label}${if (ex.unilateral) ", unilateral" else ""}]")
            val muscles = ex.strain.entries.sortedByDescending { it.value }.take(3).joinToString { "${MuscleCatalog.name(it.key)} ${it.value}%" }
            if (muscles.isNotEmpty()) append(" — $muscles")
            val last = Engine.lastEntry(d, ex.id)
            if (last != null) {
                val e = last.second
                append(" — last: ")
                append(if (ex.type == ExType.CARDIO) "${fmt1(e.minutes)} min @ ${fmt1(e.intensity)}/10"
                else e.sets.joinToString(", ") { "${it.reps}×${fmtW(it.weight)}${it.side?.let { s -> " ($s)" } ?: ""}" })
            }
            appendLine()
        }
        appendLine()
        appendLine("What I want: <describe the routine here>")
    }
}
