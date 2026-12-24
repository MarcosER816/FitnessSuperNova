package com.fitnesssupernova.avatar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.GZIPInputStream

/** The native renderer's inputs read back as the page wrote them (assets/avatar: native.json, rest.bin, body.bin.gz). */
class AvatarDataTest {
    private val dir = File("src/main/assets/avatar")
    private val meta by lazy { AvatarMeta.parse(File(dir, "native.json").readText()) }

    @Test
    fun metaHasEverything() {
        val m = meta
        assertEquals(m.NR, m.rows.size)
        assertEquals(m.NU * m.NV, m.GW)
        assertEquals(setOf("pMus", "pCore", "pDepth", "pPick", "pMain", "pAO", "pBlur", "pS0", "pS1", "pS3", "pSkin"), m.shaders.keys)
        assertTrue(m.shaders["pS1"]!!.vs.contains("sampler2DArray uT"))
        assertEquals(listOf("o0", "o1", "o2"), m.shaders["pMus"]!!.tf)
        assertEquals(m.NB, m.boneKeys.size)
        assertTrue(m.rows.all { it.nu % 2 == 0 && it.na % 2 == 0 && it.nu >= 10 })
        // every muscle the app knows is on the figure
        val ids = m.rows.map { it.id }.toSet()
        for (mu in com.fitnesssupernova.data.MuscleCatalog.muscles) assertTrue(mu.id, mu.id in ids)
    }

    @Test
    fun restFrameSizes() {
        val m = meta
        val f = AvatarFrame.from(Fsnb.of(File(dir, "rest.bin").readBytes()), m.skinU)
        assertEquals(m.NB * 12, f.BM.size)
        assertEquals(m.GW * m.NR * 4, f.GRID.size)
        assertEquals(m.PW * m.NR * 4, f.PA.size)
        assertEquals(m.NR * 8, f.DYN.size)
        assertEquals(m.GW * m.NR * 4, f.DEL.size)
        // the pelvis at rest: identity rotation
        assertEquals(1f, f.BM[0], 1e-4f); assertEquals(1f, f.BM[5], 1e-4f); assertEquals(1f, f.BM[10], 1e-4f)
        // muscle thickness is positive and points lie within the body's reach
        for (i in 0 until m.GW * m.NR) {
            assertTrue(f.GRID[i * 4 + 3] >= 0f)
            assertTrue(f.GRID[i * 4 + 1] in -.1f..1.9f)
        }
    }

    @Test
    fun bodyDecodes() {
        val bytes = GZIPInputStream(File(dir, "body.bin.gz").inputStream()).use { it.readBytes() }
        val b = Fsnb(ByteBuffer.wrap(bytes))
        val n = b.value("core", "n").num()!!.toInt()
        val p = b.floatArray("core", "aP")
        assertEquals(n * 3, p.size)
        assertTrue(p.all { it in -1f..2f })
        val i = b.ints("core", "I")
        var mx = 0
        for (k in 0 until i.capacity()) mx = maxOf(mx, i.get(k))
        assertTrue(mx < n)
        val sn = b.value("skin", "n").num()!!.toInt()
        assertEquals(sn * 4, b.size("skin", "aJ"))
        val nb = b.floatArray("skin", "NB4")
        assertEquals(((sn + 511) / 512) * 512 * 8, nb.size)
        val half = b.floatArray("skin", "aE")
        assertTrue(half.all { !it.isNaN() && kotlin.math.abs(it) < 1f })
    }
}
