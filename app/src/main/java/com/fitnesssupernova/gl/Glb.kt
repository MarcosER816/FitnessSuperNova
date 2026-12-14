package com.fitnesssupernova.gl

import android.content.Context
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One vertex attribute: tightly packed bytes ready for glBufferData. */
class Attr(val data: ByteBuffer, val size: Int, val glType: Int, val normalized: Boolean, val count: Int)

class MeshData(val name: String, val attrs: Map<String, Attr>, val indices: ShortArray) {
    fun floats(name: String): FloatArray {
        val a = attrs.getValue(name)
        val fb = a.data.duplicate().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(a.count * a.size).also { fb.get(it) }
    }
    fun bytes(name: String): ByteArray {
        val a = attrs.getValue(name)
        return ByteArray(a.count * a.size).also { a.data.duplicate().get(it) }
    }
}

/** Minimal binary glTF 2.0 reader: float / unsigned-byte vertex attributes and uint16 indices. */
object Glb {
    @Volatile private var cache: List<MeshData>? = null

    fun load(context: Context, asset: String = "body.glb"): List<MeshData> {
        cache?.let { return it }
        synchronized(this) {
            cache?.let { return it }
            val bytes = context.assets.open(asset).use { it.readBytes() }
            return parse(bytes).also { cache = it }
        }
    }

    fun parse(bytes: ByteArray): List<MeshData> {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(bb.int == 0x46546C67) { "Not a GLB file" }
        bb.int; bb.int
        var json: JSONObject? = null
        var binStart = -1
        while (bb.remaining() >= 8) {
            val len = bb.int
            val type = bb.int
            val start = bb.position()
            when (type) {
                0x4E4F534A -> json = JSONObject(String(bytes, start, len, Charsets.UTF_8))
                0x004E4942 -> binStart = start
            }
            bb.position(start + len)
        }
        val gltf = json ?: error("GLB has no JSON chunk")
        require(binStart >= 0) { "GLB has no BIN chunk" }
        val views = gltf.getJSONArray("bufferViews")
        val accessors = gltf.getJSONArray("accessors")

        fun attr(i: Int): Attr {
            val a = accessors.getJSONObject(i)
            val v = views.getJSONObject(a.getInt("bufferView"))
            val size = when (a.getString("type")) { "SCALAR" -> 1; "VEC2" -> 2; "VEC3" -> 3; else -> 4 }
            val ct = a.getInt("componentType")
            val compBytes = when (ct) { 5126, 5125 -> 4; 5123, 5122 -> 2; else -> 1 }
            val count = a.getInt("count")
            val off = binStart + v.optInt("byteOffset", 0) + a.optInt("byteOffset", 0)
            val buf = ByteBuffer.allocateDirect(count * size * compBytes).order(ByteOrder.nativeOrder())
            buf.put(bytes, off, count * size * compBytes).position(0)
            return Attr(buf, size, ct, a.optBoolean("normalized", false), count)
        }

        val meshes = gltf.getJSONArray("meshes")
        return (0 until meshes.length()).map { m ->
            val mesh = meshes.getJSONObject(m)
            val prim = mesh.getJSONArray("primitives").getJSONObject(0)
            val attrs = prim.getJSONObject("attributes")
            val map = attrs.keys().asSequence().associateWith { attr(attrs.getInt(it)) }
            val ia = attr(prim.getInt("indices"))
            val idx = ShortArray(ia.count)
            ia.data.duplicate().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(idx)
            MeshData(mesh.optString("name", "mesh$m"), map, idx)
        }
    }
}
