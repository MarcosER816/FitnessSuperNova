package com.fitnesssupernova.gl

import com.fitnesssupernova.anim.Baked
import com.fitnesssupernova.data.Muscle
import com.fitnesssupernova.data.MuscleGroup

/** What the 3D body should show. Colours are ARGB ints. */
data class BodyProps(
    val colors: Map<String, Int> = emptyMap(),
    val defaultColor: Int = 0xFF6B7280.toInt(),
    val background: Int = 0xFF0D0F14.toInt(),
    val focusGroup: MuscleGroup? = null,
    val selected: String? = null,
    val blink: String? = null,
    val blinkColor: Int = 0xFF3B82F6.toInt(),
    /** muscles without a colour are dimmed (e.g. muscle editor) */
    val dimOthers: Boolean = false,
    /** show the deep layer: muscles that cover others are peeled away */
    val deep: Boolean = false,
    /** a baked exercise movement to play in a loop (or one still pose); null = standing */
    val motion: Baked? = null,
    /** the weight of the movement, all of it (null: a usual one for its equipment) */
    val motionKg: Double? = null,
    /** move the camera to frame the movement (and its best side) when a new one arrives */
    val frameMotion: Boolean = true,
    /** who keeps the movement's time (follow-along in a workout); null = it loops from when it appears */
    val clock: MotionClock? = null,
    /** every muscle in its own anatomy colour instead of [colors] / [defaultColor] */
    val anatomy: Boolean = false,
    /** what to show: [LAYER_MUSCLE] (coloured muscles), [LAYER_FAT] or [LAYER_SKIN] */
    val layer: String = LAYER_MUSCLE,
    /** muscles coloured by how hard they work at this moment (the avatar's own effort estimate) */
    val effort: Boolean = false,
)

const val LAYER_MUSCLE = "muscle"
const val LAYER_FAT = "fat"
const val LAYER_SKIN = "skin"

/** How the app colours muscles on the 3D body. */
object BodyColors {
    private const val DARK = 0xFF15171D.toInt()

    /** Colour of one muscle under the given props (blinkK = blink phase 0..1). */
    fun muscleColor(p: BodyProps, m: Muscle, blinkK: Float): Int {
        var c = if (p.anatomy) m.color.toInt() else shade(p.colors[m.id] ?: p.defaultColor, m.shade)
        val inFocus = p.focusGroup == null || m.group == p.focusGroup
        if (p.blink != null) {
            c = if (m.id == p.blink) lerpColor(p.defaultColor, p.blinkColor, blinkK) else lerpColor(p.defaultColor, DARK, 0.55f)
        }
        if (!inFocus) c = lerpColor(c, DARK, 0.78f)
        else if (p.dimOthers && p.colors[m.id] == null) c = lerpColor(c, DARK, 0.5f)
        if (p.selected != null) {
            c = if (m.id == p.selected) lerpColor(c, 0xFFFFFFFF.toInt(), 0.25f) else lerpColor(c, DARK, 0.4f)
        }
        return c
    }

    /** lightness steps of a status colour by [Muscle.shade], so muscles that touch never share the exact colour */
    private val SHADE_K = floatArrayOf(0f, 0.16f, -0.16f, 0.3f, -0.28f)

    fun shade(c: Int, s: Int): Int {
        val k = SHADE_K[s.coerceIn(0, SHADE_K.size - 1)]
        return if (k >= 0) lerpColor(c, 0xFFFFFFFF.toInt(), k) else lerpColor(c, 0xFF000000.toInt(), -k)
    }

    fun lerpColor(a: Int, b: Int, k: Float): Int {
        fun ch(s: Int) = ((((a shr s) and 0xFF) * (1 - k) + ((b shr s) and 0xFF) * k).toInt() and 0xFF) shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }
}
