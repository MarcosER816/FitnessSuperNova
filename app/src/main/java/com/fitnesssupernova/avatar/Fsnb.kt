package com.fitnesssupernova.avatar

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

/**
 * The avatar's saved arrays (tools/muscle_generator/src/65_cache.js): 'FSNB', version, header length, a JSON header, then the
 * arrays, each packed as its header entry says. Arrays come back as the shaders want them: floats, or whole numbers for indices.
 */
class Fsnb(private val buf: ByteBuffer) {
    private val head: JsonObject
    private val base: Int

    init {
        buf.order(ByteOrder.LITTLE_ENDIAN)
        require(buf.getInt(0) == 0x424e5346 && buf.getInt(4) == 1) { "not an FSNB v1 file" }
        val hl = buf.getInt(8)
        val hb = ByteArray(hl)
        for (i in 0 until hl) hb[i] = buf.get(12 + i)
        head = Json.parseToJsonElement(String(hb, Charsets.UTF_8).trimEnd('\u0000', ' ')).jsonObject
        base = 12 + hl
    }

    fun parts(): Set<String> = head["parts"]!!.jsonObject.keys
    fun keys(part: String): Set<String> = entries(part).keys
    private fun entries(part: String) = head["parts"]!!.jsonObject[part]?.jsonObject ?: error("no part $part")
    private fun entry(part: String, key: String) = entries(part)[key]?.jsonObject ?: error("no $part.$key")

    /** a value saved as it is (counts, ranges) */
    fun value(part: String, key: String): JsonElement? = entries(part)[key]?.jsonObject?.get("val")

    fun has(part: String, key: String) = entries(part).containsKey(key)
    fun size(part: String, key: String) = entry(part, key)["n"]!!.jsonPrimitive.int

    /** any array as floats, in a direct buffer (for GL) */
    fun floats(part: String, key: String): FloatBuffer {
        val e = entry(part, key)
        val n = e["n"]!!.jsonPrimitive.int
        val out = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        decode(e, n) { i, v -> out.put(i, v) }
        return out
    }

    fun floatArray(part: String, key: String): FloatArray {
        val e = entry(part, key)
        val n = e["n"]!!.jsonPrimitive.int
        val out = FloatArray(n)
        decode(e, n) { i, v -> out[i] = v }
        return out
    }

    /** a whole-number array (u32 indices, u8 bone numbers) */
    fun ints(part: String, key: String): IntBuffer {
        val e = entry(part, key)
        val n = e["n"]!!.jsonPrimitive.int
        val o = base + e["off"]!!.jsonPrimitive.int
        val out = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
        when (val enc = e["enc"]!!.jsonPrimitive.content) {
            "u32", "i32f" -> for (i in 0 until n) out.put(i, buf.getInt(o + i * 4))
            "u8", "u8f" -> for (i in 0 until n) out.put(i, buf.get(o + i).toInt() and 0xFF)
            "u16f" -> for (i in 0 until n) out.put(i, buf.getShort(o + i * 2).toInt() and 0xFFFF)
            else -> error("$enc is not whole numbers")
        }
        return out
    }

    private inline fun decode(e: JsonObject, n: Int, put: (Int, Float) -> Unit) {
        val o = base + e["off"]!!.jsonPrimitive.int
        when (val enc = e["enc"]!!.jsonPrimitive.content) {
            "f32" -> for (i in 0 until n) put(i, buf.getFloat(o + i * 4))
            "u32", "i32f" -> for (i in 0 until n) put(i, buf.getInt(o + i * 4).toFloat())
            "u8", "u8f" -> for (i in 0 until n) put(i, (buf.get(o + i).toInt() and 0xFF).toFloat())
            "n8" -> for (i in 0 until n) put(i, (buf.get(o + i).toInt() and 0xFF) / 255f)
            "u16f" -> for (i in 0 until n) put(i, (buf.getShort(o + i * 2).toInt() and 0xFFFF).toFloat())
            "n16" -> for (i in 0 until n) put(i, (buf.getShort(o + i * 2).toInt() and 0xFFFF) / 65535f)
            "s16" -> for (i in 0 until n) put(i, buf.getShort(o + i * 2) / 32767f)
            "f16" -> for (i in 0 until n) put(i, HALF[buf.getShort(o + i * 2).toInt() and 0xFFFF])
            "q16" -> {
                val c = e["c"]!!.jsonPrimitive.int
                val lo = e["lo"]!!.jsonArray.map { it.jsonPrimitive.double.toFloat() }
                val sc = e["sc"]!!.jsonArray.map { it.jsonPrimitive.double.toFloat() }
                for (i in 0 until n) put(i, (buf.getShort(o + i * 2).toInt() and 0xFFFF) * sc[i % c] + lo[i % c])
            }
            else -> error("unknown packing $enc")
        }
    }

    companion object {
        /** half floats, all 65536 of them */
        val HALF: FloatArray by lazy {
            FloatArray(65536) { h ->
                val s = if (h and 0x8000 != 0) -1f else 1f
                val e = (h ushr 10) and 31
                val m = h and 1023
                s * when (e) {
                    0 -> m * 5.960464477539063e-8f
                    31 -> if (m != 0) Float.NaN else Float.POSITIVE_INFINITY
                    else -> Math.pow(2.0, (e - 15).toDouble()).toFloat() * (1 + m / 1024f)
                }
            }
        }

        fun of(bytes: ByteArray) = Fsnb(ByteBuffer.wrap(bytes))
    }
}
