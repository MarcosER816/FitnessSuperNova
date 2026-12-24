package com.fitnesssupernova.avatar

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A shader pair as the generator page builds it, and the outputs transform feedback keeps (null: it draws). */
class ShaderSrc(val vs: String, val fs: String, val tf: List<String>?)

/** One muscle surface (a muscle on one side): its row in the data textures. */
class Row(
    val i: Int, val id: String, val k: Int, val sx: Int, val side: String, val sheet: Boolean, val ten: Boolean,
    /** layer: 1 lies on top, 2 and up lie under others */
    val L: Int,
    /** mesh size along the fibers and around */
    val nu: Int, val na: Int,
    /** which way is out */
    val sg: Int,
    /** first fiber */
    val f0: Int,
)

/** The skin passes' settings for one build and pose (45_skin.js skinU). */
class SkinU(
    val uDf: FloatArray, val uFat: Float, val uEv: Float, val uFc: FloatArray, val uFem: Float, val uPush: Float,
    val uBust: FloatArray, val uPl: FloatArray, val uBend: FloatArray, val uBend2: FloatArray,
    /** smoothing steps: kind, then uK */
    val steps: List<FloatArray>, val uOff: Float, val uSag: FloatArray,
)

/**
 * The fixed part of the avatar as the generator page hands it over (tools/export_native.js -> assets/avatar/native.json):
 * shaders, sizes, rows, bones, and the starting camera and light.
 */
class AvatarMeta(val j: JsonObject) {
    private fun i(k: String) = j[k]!!.jsonPrimitive.int
    private fun f(k: String) = j[k]!!.jsonPrimitive.double.toFloat()

    val glh = j["GLH"]!!.jsonPrimitive.content
    val NU = i("NU"); val NV = i("NV"); val GW = i("GW"); val NR = i("NR"); val NB = i("NB"); val PW = i("PW"); val SW = i("SW"); val SM = i("SM")
    val AOS = f("AOS"); val FOV = f("FOV"); val NEAR = f("NEAR"); val FARZ = f("FARZ")
    val tones = mat(j["TONES"]!!)
    val hairs = mat(j["HAIRS"]!!)
    val HU = vec(j["HU"]!!); val HN = vec(j["HN"]!!); val HL = vec(j["HL"]!!); val GRIP = vec(j["GRIP"]!!)
    val boneKeys: List<String> = j["bones"]!!.jsonArray.map { it.jsonObject["k"]!!.jsonPrimitive.content }
    val bone: Map<String, Int> = boneKeys.withIndex().associate { it.value to it.index }
    val rows: List<Row> = j["rows"]!!.jsonArray.mapIndexed { n, e ->
        val o = e.jsonObject
        fun oi(k: String) = o[k]!!.jsonPrimitive.int
        Row(n, o["id"]!!.jsonPrimitive.content, oi("k"), oi("sx"), o["S"]!!.jsonPrimitive.content, o["sheet"]!!.jsonPrimitive.boolean,
            o["ten"]!!.jsonPrimitive.boolean, oi("L"), oi("nu"), oi("na"), oi("sg"), oi("f0"))
    }
    val shaders: Map<String, ShaderSrc> = j["shaders"]!!.jsonObject.mapValues { (_, v) ->
        val o = v.jsonObject
        ShaderSrc(o["vs"]!!.jsonPrimitive.content, o["fs"]!!.jsonPrimitive.content,
            (o["tf"] as? JsonArray)?.map { it.jsonPrimitive.content })
    }
    val height = j["build"]!!.jsonObject["fr"]!!.jsonObject["height"]!!.jsonPrimitive.double.toFloat()
    val fem = j["build"]!!.jsonObject["fem"]!!.jsonPrimitive.double.toFloat()
    val tone = j["opt"]!!.jsonObject["tone"]!!.jsonPrimitive.double.toFloat()
    val lightAz = j["light"]!!.jsonObject["az"]!!.jsonPrimitive.double.toFloat()
    val lightEl = j["light"]!!.jsonObject["el"]!!.jsonPrimitive.double.toFloat()
    val skinU = skinU(j["skinU"]!!.jsonObject)

    companion object {
        fun parse(text: String) = AvatarMeta(Json.parseToJsonElement(text).jsonObject)
        fun vec(e: JsonElement) = e.jsonArray.map { it.jsonPrimitive.double.toFloat() }.toFloatArray()
        fun mat(e: JsonElement) = e.jsonArray.map { vec(it) }
        fun skinU(o: JsonObject): SkinU {
            fun v(k: String) = vec(o[k]!!)
            fun s(k: String) = o[k]!!.jsonPrimitive.double.toFloat()
            return SkinU(v("uDf"), s("uFat"), s("uEv"), v("uFc"), s("uFem"), s("uPush"), v("uBust"), v("uPl"), v("uBend"), v("uBend2"),
                o["steps"]!!.jsonArray.map { vec(it) }, s("uOff"), v("uSag"))
        }
    }
}

/** What the page uploads to the GPU for one build and pose (rest.bin, or computed by the app's own engine). */
class AvatarFrame(
    /** skinning matrices, 12 floats (3 rows) per bone */
    val BM: FloatArray,
    /** muscle surfaces: GW points per row, xyz + thickness */
    val GRID: FloatArray,
    /** muscle shape parameters, PW texels per row */
    val PA: FloatArray,
    /** live values, 2 texels per row: activation, strain, state, k%23 | tint */
    val DYN: FloatArray,
    /** skin: how far each muscle point moved off the bones, how the fat follows, how hard each muscle is */
    val DEL: FloatArray, val FAT: FloatArray, val ACD: FloatArray,
    /** fiber nodes and their normals (for the camera) */
    val X: FloatArray, val XN: FloatArray,
    val skinU: SkinU,
) {
    companion object {
        fun from(f: Fsnb, skinU: SkinU) = AvatarFrame(
            f.floatArray("d", "BM"), f.floatArray("d", "GRID"), f.floatArray("d", "PA"), f.floatArray("d", "DYN"),
            f.floatArray("d", "DEL"), f.floatArray("d", "FAT"), f.floatArray("d", "ACD"), f.floatArray("d", "X"), f.floatArray("d", "XN"), skinU,
        )
    }
}

/** a JSON number or null */
internal fun JsonElement?.num(): Double? = if (this == null || this is JsonNull) null else jsonPrimitive.double
