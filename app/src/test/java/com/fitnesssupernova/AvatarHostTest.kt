package com.fitnesssupernova

import com.fitnesssupernova.anim.Baker
import com.fitnesssupernova.anim.Presets
import com.fitnesssupernova.data.MuscleCatalog
import com.fitnesssupernova.data.MuscleGroup
import com.fitnesssupernova.gl.Avatar
import com.fitnesssupernova.gl.BodyProps
import com.fitnesssupernova.gl.LAYER_SKIN
import com.fitnesssupernova.gl.MotionClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** What the app tells the avatar page (FSN.set): everything at first, then only what changed. */
class AvatarHostTest {
    private val status = BodyProps(colors = mapOf("bic" to 0xFFEF4444.toInt(), "trilong" to 0xFF22C55E.toInt()), defaultColor = 0xFF6B7280.toInt())

    @Test fun firstEverythingThenChanges() {
        val s = Avatar.Slot().apply { props = status; initialYaw = .6f }
        val first = Avatar.payload(s)!!
        for (k in listOf("\"mode\":\"embed\"", "\"layer\":\"muscle\"", "\"deep\":false", "\"colors\":{", "\"bic\":-1096636", "\"blink\":null", "\"motion\":null", "\"focus\":{\"ids\":[],\"yaw\":0.6,\"snap\":true}"))
            assertTrue(k, k in first)
        // every muscle of the app gets a colour
        assertEquals(MuscleCatalog.muscles.size, Regex("\"colors\":\\{([^}]*)}").find(first)!!.groupValues[1].split(',').size)
        assertNull("nothing changed", Avatar.payload(s))
        s.props = status.copy(deep = true, layer = LAYER_SKIN)
        assertEquals("{\"layer\":\"skin\",\"deep\":true}", Avatar.payload(s))
        s.props = s.props.copy(focusGroup = MuscleGroup.BACK)
        val f = Avatar.payload(s)!!
        assertTrue(f, Regex("\"focus\":\\{\"ids\":\\[[^]]*\"lat\"").containsMatchIn(f) && "\"snap\":false" in f && "\"colors\":" in f)
    }

    @Test fun editorAndEffortLeaveTheColoursToTheAvatar() {
        val e = Avatar.Slot().apply { editor = true }
        val j = Avatar.payload(e)!!
        assertTrue(j, "\"mode\":\"native\"" in j && "colors" !in j)
        val s = Avatar.Slot().apply { props = status.copy(effort = true) }
        assertTrue("\"colors\":null" in Avatar.payload(s)!!)
    }

    @Test fun movementWithClockAndWeight() {
        val b = Baker.bake(Presets.all.getValue("Biceps curl"), emptyMap())
        val c = MotionClock().apply { nowMs = { 0L }; seek(1.5) }
        val s = Avatar.Slot().apply { props = status.copy(motion = b, motionKg = 24.0, clock = c, dimOthers = true) }
        val j = Avatar.payload(s)!!
        assertTrue("\"motion\":{\"key\":" in j && "\"clock\":{\"t\":1.5,\"run\":false}" in j && "\"focus\"" !in j)
        assertTrue("\"L\":12" in j || "\"L\":24" in j)
        // what the page gets in the previews (tools/avatar_shots.js)
        val dir = System.getenv("MOTION_DIR")?.let { File(it).apply { mkdirs() } } ?: return
        val scenes = listOf(
            "host_status" to Avatar.payload(Avatar.Slot().apply { props = status; initialYaw = .6f }),
            "host_back" to Avatar.payload(Avatar.Slot().apply { props = status.copy(focusGroup = MuscleGroup.BACK) }),
            "host_blink" to Avatar.payload(Avatar.Slot().apply { props = status.copy(blink = "dela", focusGroup = MuscleGroup.SHOULDERS) }),
            "host_curl" to j,
            "host_effort" to Avatar.payload(Avatar.Slot().apply { props = status.copy(motion = b, motionKg = 24.0, effort = true) }),
            "host_anatomy_deep" to Avatar.payload(Avatar.Slot().apply { props = status.copy(anatomy = true, deep = true) }),
        )
        File(dir, "host_scenes.json").writeText(scenes.joinToString(",", "[", "]") { (n, p) -> "{\"name\":\"$n\",\"set\":$p,\"wait\":9000}" })
    }
}
