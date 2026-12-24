package com.fitnesssupernova.avatar

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A movement from the app (anim/AvatarMotion.kt writes it, 75_motion.js plays it): joint angles per frame, where the pelvis is in
 * the room, what the body rests on, the equipment and the weights. See the field list at the top of 75_motion.js.
 */
class Mot(o: JsonObject) {
    val key = o["key"]?.jsonPrimitive?.content ?: ""
    val fps = o["fps"]?.jsonPrimitive?.double ?: 30.0
    val frames = o["frames"]?.jsonPrimitive?.double?.toInt() ?: 1
    val speed = o["speed"]?.jsonPrimitive?.doubleOrNull ?: 1.0
    val frame = o["frame"]?.jsonPrimitive?.booleanOrNull != false
    val snap = o["snap"]?.jsonPrimitive?.booleanOrNull == true
    val bones: List<String> = o["bones"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
    val A = nums(o["A"]); val P = nums(o["P"]); val R = nums(o["R"]); val ref = (o["ref"] as? JsonArray)?.let { nums(it) }
    val grip = nums(o["grip"]).let { if (it.size >= 2) it else doubleArrayOf(0.0, 0.0) }
    val support = o["support"]?.jsonPrimitive?.content ?: "feet"
    /** y: "sole", "shin" or kinds of body point; xz / xyz: a point kept in place */
    val anchorY: String?; val anchorKinds: Int; val anchorXz: String?; val anchorXyz: String?
    val pieces: List<Piece> = (o["pieces"] as? JsonArray)?.map { p -> val q = p.jsonObject; Piece(q["s"]!!.jsonPrimitive.double.toInt(), q["c"]!!.jsonPrimitive.double.toLong(), q["a"]?.jsonPrimitive?.content ?: "") } ?: emptyList()
    val pts: Map<String, DoubleArray> = (o["pts"] as? JsonObject)?.mapValues { nums(it.value) } ?: emptyMap()
    val holdL = (o["hold"] as? JsonObject)?.get("L")?.jsonPrimitive?.doubleOrNull ?: 0.0
    val holdR = (o["hold"] as? JsonObject)?.get("R")?.jsonPrimitive?.doubleOrNull ?: 0.0
    val loads: List<Load> = (o["loads"] as? JsonArray)?.map { l -> val q = l.jsonObject; Load(q["at"]!!.jsonPrimitive.content, q["kg"]!!.jsonPrimitive.double, (q["pulley"] as? JsonArray)?.let { nums(it) }, (q["dir"] as? JsonArray)?.let { nums(it) }) } ?: emptyList()
    val work: Map<String, DoubleArray> = (o["work"] as? JsonObject)?.mapValues { nums(it.value) } ?: emptyMap()
    val view = nums(o["view"])
    /** where the app's hands and feet touched the floor (1) or equipment that stays put (2 + piece): per end, per frame kind, x, y, z */
    val touch: Map<String, DoubleArray> = (o["touch"] as? JsonObject)?.mapValues { nums(it.value) } ?: emptyMap()
    /** per piece: how deep the planning body's rounded shapes went into it (its own fit: the avatar may go as deep) */
    val clear = nums(o["clear"])
    /** the pieces the planning body rests on (by its trunk or seat) */
    val rest: Set<Int> = (o["rest"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content.toIntOrNull() }?.toSet() ?: emptySet()

    class Piece(val s: Int, val c: Long, val a: String)
    class Load(val at: String, val kg: Double, val pulley: DoubleArray?, val dir: DoubleArray?)

    // the frame being shown: two frames and how far between
    var f0 = 0; var f1 = 0; var u = 0.0

    init {
        val a = o["anchor"] as? JsonObject
        val y = a?.get("y") as? JsonPrimitive
        anchorKinds = y?.intOrNull ?: 0
        anchorY = if (y == null) null else if (y.isString) y.content else null
        anchorXz = a?.get("xz")?.jsonPrimitive?.content
        anchorXyz = a?.get("xyz")?.jsonPrimitive?.content
    }

    fun lerpF(arr: DoubleArray, n: Int, o: Int = 0): Double { val i0 = f0 * n + o; val i1 = f1 * n + o; return arr[i0] + (arr[i1] - arr[i0]) * u }
    fun lerp3(arr: DoubleArray, o: Int = 0) = doubleArrayOf(lerpF(arr, 3, o), lerpF(arr, 3, o + 1), lerpF(arr, 3, o + 2))

    /** the touch of end [k] now: kind (the stronger of the two frames), how much of it (0..1), the app's point; null: free */
    fun touchNow(k: String): Triple<Int, Double, DoubleArray>? {
        val v = touch[k] ?: return null
        val k0 = v[f0 * 4].toInt(); val k1 = v[f1 * 4].toInt()
        if (k0 == 0 && k1 == 0) return null
        val w = (if (k0 != 0) 1 - u else 0.0) + (if (k1 != 0) u else 0.0)
        val p = if (k0 == 0) DoubleArray(3) { v[f1 * 4 + 1 + it] } else if (k1 == 0) DoubleArray(3) { v[f0 * 4 + 1 + it] }
            else DoubleArray(3) { v[f0 * 4 + 1 + it] + (v[f1 * 4 + 1 + it] - v[f0 * 4 + 1 + it]) * u }
        return Triple(if (k0 != 0) k0 else k1, w, p)
    }

    /** the frame at [t] seconds into the movement */
    fun at(t: Double): Boolean {
        val F = frames
        val pos = if (F > 1) (((t * fps) % F) + F) % F else 0.0
        f0 = Math.floor(pos).toInt() % F; f1 = (f0 + 1) % F; u = pos - Math.floor(pos)
        return F > 1
    }

    companion object {
        fun parse(json: String) = Mot(Json.parseToJsonElement(json).jsonObject)
        private fun nums(e: kotlinx.serialization.json.JsonElement?): DoubleArray = (e as? JsonArray)?.let { a -> DoubleArray(a.size) { a[it].jsonPrimitive.double } } ?: DoubleArray(0)
    }
}
