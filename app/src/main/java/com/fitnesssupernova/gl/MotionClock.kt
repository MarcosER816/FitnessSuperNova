package com.fitnesssupernova.gl

import android.os.SystemClock

/**
 * Time of a movement that the user controls (start, pause, restart), shared by the renderer and the screen
 * that follows the reps. Without a clock a movement just loops from when it appears.
 */
class MotionClock {
    @Volatile private var base = 0.0
    @Volatile private var since = -1L
    /** set in tests, where there is no frame clock */
    var nowMs: () -> Long = { SystemClock.uptimeMillis() }
    /** told when the time jumps, starts or stops (the avatar keeps its own time between) */
    @Volatile var listener: (() -> Unit)? = null

    val running: Boolean get() = since >= 0
    fun now(): Double = base + if (since >= 0) (nowMs() - since) / 1000.0 else 0.0
    fun play() { if (since < 0) { since = nowMs(); listener?.invoke() } }
    fun pause() { base = now(); since = -1; listener?.invoke() }
    /** jumps to [t] seconds, keeping it running or paused */
    fun seek(t: Double) { base = t; if (since >= 0) since = nowMs(); listener?.invoke() }
}
