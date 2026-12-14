package com.fitnesssupernova

import com.fitnesssupernova.data.MuscleCatalog
import org.junit.Test
import java.io.File

/** Writes the muscle ellipsoids to build/catalog.json for tools/preview_body.py (no-op otherwise). */
class CatalogDump {
    @Test fun dump() {
        val out = System.getenv("CATALOG_DUMP") ?: return
        val json = MuscleCatalog.muscles.joinToString(",\n", "[", "]") { m ->
            val parts = m.parts.joinToString(",") { p -> "[${p.x},${p.y},${p.z},${p.rx},${p.ry},${p.rz},${p.ax},${p.ay},${p.az}]" }
            """{"id":"${m.id}","group":"${m.group.name}","mirror":${m.mirror},"deep":${m.deep},"parts":[$parts]}"""
        }
        File(out).writeText(json)
    }
}
