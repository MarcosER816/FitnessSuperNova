package com.fitnesssupernova.gl

import android.content.Context
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MeshData(val name: String, val positions: FloatArray, val normals: FloatArray, val indices: ShortArray)

/** Minimal binary glTF 2.0 reader: float VEC3 positions/normals and uint16 indices. */
object Glb {
    @Volatile private var cache: Map<String, MeshData>? = null

    fun load(context: Context, asset: String = "body.glb"): Map<String, MeshData> {
        cache?.let { return it }
        val bytes = context.assets.open(asset).use { it.readBytes() }
        return parse(bytes).also { cache = it }
    }

    fun parse(bytes: ByteArray): Map<String, MeshData> {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(bb.int == 0x46546C67) { "Not a GLB file" }
        bb.int // version
        bb.int // length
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

        fun accessorBuffer(i: Int): Triple<ByteBuffer, Int, Int> {
            val a = accessors.getJSONObject(i)
            val v = views.getJSONObject(a.getInt("bufferView"))
            val off = binStart + v.optInt("byteOffset", 0) + a.optInt("byteOffset", 0)
            val buf = ByteBuffer.wrap(bytes, off, v.getInt("byteLength")).order(ByteOrder.LITTLE_ENDIAN)
            return Triple(buf, a.getInt("count"), a.getInt("componentType"))
        }

        fun floats(i: Int): FloatArray {
            val (buf, count, _) = accessorBuffer(i)
            return FloatArray(count * 3) { buf.float }
        }

        fun shorts(i: Int): ShortArray {
            val (buf, count, ct) = accessorBuffer(i)
            return when (ct) {
                5123 -> ShortArray(count) { buf.short }
                5121 -> ShortArray(count) { (buf.get().toInt() and 0xFF).toShort() }
                else -> ShortArray(count) { buf.int.toShort() }
            }
        }

        val meshes = gltf.getJSONArray("meshes")
        val out = LinkedHashMap<String, MeshData>()
        for (m in 0 until meshes.length()) {
            val mesh = meshes.getJSONObject(m)
            val prim = mesh.getJSONArray("primitives").getJSONObject(0)
            val attrs = prim.getJSONObject("attributes")
            val name = mesh.optString("name", "mesh$m")
            out[name] = MeshData(name, floats(attrs.getInt("POSITION")), floats(attrs.getInt("NORMAL")), shorts(prim.getInt("indices")))
        }
        return out
    }
}
