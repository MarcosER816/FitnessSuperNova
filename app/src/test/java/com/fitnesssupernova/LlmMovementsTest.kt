package com.fitnesssupernova

import com.fitnesssupernova.anim.Baked
import com.fitnesssupernova.anim.Baker
import com.fitnesssupernova.anim.MovementGuide
import java.io.File
import org.junit.Test

/**
 * Tooling, not a check: writes the guide an LLM gets (GUIDE_OUT) and bakes movements written from it
 * (LLM_DIR/<name>.json, e.g. tools/llm_movements → LLM_DIR/out/<name>.bin, notes in LLM_DIR/out/notes.txt) for the preview tool.
 */
class LlmMovementsTest {
    @Test fun dump() {
        System.getenv("GUIDE_OUT")?.let { File(it).writeText(MovementGuide.guide()) }
        val dir = System.getenv("LLM_DIR")?.let { File(it) } ?: return
        val out = File(dir, "out").apply { mkdirs() }
        val notes = StringBuilder()
        dir.listFiles { f -> f.extension == "json" }!!.sortedBy { it.name }.forEach { f ->
            val c = MovementGuide.check(f.readText())
            notes.appendLine("${f.nameWithoutExtension}: ${c.notes.ifEmpty { listOf("ok") }.joinToString("; ")}")
            Baked.write(File(out, f.nameWithoutExtension + ".bin"), 0, Baker.bake(c.movement, emptyMap()))
        }
        File(out, "notes.txt").writeText(notes.toString())
    }
}
