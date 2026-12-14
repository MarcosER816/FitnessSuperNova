package com.fitnesssupernova.gl

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Unit shapes for equipment, as interleaved position + normal triangles (counter-clockwise from outside). */
object PropMeshes {
    /** radius 1, along y from -0.5 to 0.5, with caps */
    fun cylinder(seg: Int = 24): FloatArray {
        val v = ArrayList<Float>()
        fun put(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) { v += x; v += y; v += z; v += nx; v += ny; v += nz }
        for (i in 0 until seg) {
            val a0 = (2 * PI * i / seg).toFloat(); val a1 = (2 * PI * (i + 1) / seg).toFloat()
            val x0 = sin(a0); val z0 = cos(a0); val x1 = sin(a1); val z1 = cos(a1)
            // side
            put(x0, -.5f, z0, x0, 0f, z0); put(x1, -.5f, z1, x1, 0f, z1); put(x1, .5f, z1, x1, 0f, z1)
            put(x0, -.5f, z0, x0, 0f, z0); put(x1, .5f, z1, x1, 0f, z1); put(x0, .5f, z0, x0, 0f, z0)
            // caps
            put(0f, .5f, 0f, 0f, 1f, 0f); put(x0, .5f, z0, 0f, 1f, 0f); put(x1, .5f, z1, 0f, 1f, 0f)
            put(0f, -.5f, 0f, 0f, -1f, 0f); put(x1, -.5f, z1, 0f, -1f, 0f); put(x0, -.5f, z0, 0f, -1f, 0f)
        }
        return v.toFloatArray()
    }

    /** 1 × 1 × 1, centred */
    fun box(): FloatArray {
        val v = ArrayList<Float>()
        // each face: normal, two in-face axes (u × w = n)
        val faces = listOf(
            floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f), floatArrayOf(-1f, 0f, 0f, 0f, 0f, 1f, 0f, 1f, 0f),
            floatArrayOf(0f, 1f, 0f, 0f, 0f, 1f, 1f, 0f, 0f), floatArrayOf(0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f),
            floatArrayOf(0f, 0f, 1f, 1f, 0f, 0f, 0f, 1f, 0f), floatArrayOf(0f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, 0f),
        )
        for (f in faces) {
            fun corner(a: Float, b: Float) = FloatArray(3) { f[it] * .5f + f[3 + it] * a + f[6 + it] * b }
            val c = listOf(corner(-.5f, -.5f), corner(.5f, -.5f), corner(.5f, .5f), corner(-.5f, .5f))
            for (k in intArrayOf(0, 1, 2, 0, 2, 3)) { c[k].forEach { v += it }; v += f[0]; v += f[1]; v += f[2] }
        }
        return v.toFloatArray()
    }
}
