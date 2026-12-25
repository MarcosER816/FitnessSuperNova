package com.fitnesssupernova.camera

// The person the camera sees, as MediaPipe Pose Landmarker returns them (33 landmarks), which of them are sure enough to
// draw, and how they connect. Ported from the Pose Tracker app (github.com/MarcosER816/Pruebas: pose/PoseFrame.kt,
// pose/JointGate.kt, pose/Skeleton.kt, pose/FitTransform.kt).

/** One landmark: [x] and [y] from 0 to 1 across the upright image; [confidence] how sure the model is it is there to see. */
data class PosePoint(val x: Float, val y: Float, val confidence: Float)

/** A landmark in metres around the hips (MediaPipe's world landmarks): angles between them do not depend on the view. */
data class WorldPoint(val x: Float, val y: Float, val z: Float)

/** The person in one camera image. [shown] says which of [points] to draw; [mirrored] for the front camera. */
class PoseFrame(
    val points: List<PosePoint>,
    val world: List<WorldPoint>,
    val shown: List<Boolean>,
    val imageWidth: Int,
    val imageHeight: Int,
    val mirrored: Boolean,
)

enum class Side { LEFT, RIGHT, CENTER }

data class Limb(val from: Int, val to: Int, val side: Side)

/** Which of the 33 landmarks are drawn and how they connect (left and right are the person's own sides). */
object Skeleton {
    const val COUNT = 33
    const val NOSE = 0
    const val L_SHOULDER = 11; const val R_SHOULDER = 12
    const val L_ELBOW = 13; const val R_ELBOW = 14
    const val L_WRIST = 15; const val R_WRIST = 16
    const val L_HIP = 23; const val R_HIP = 24
    const val L_KNEE = 25; const val R_KNEE = 26
    const val L_ANKLE = 27; const val R_ANKLE = 28

    val limbs: List<Limb> = listOf(
        Limb(11, 12, Side.CENTER), Limb(23, 24, Side.CENTER), Limb(11, 23, Side.CENTER), Limb(12, 24, Side.CENTER),
        Limb(11, 13, Side.LEFT), Limb(13, 15, Side.LEFT), Limb(15, 21, Side.LEFT), Limb(15, 19, Side.LEFT), Limb(15, 17, Side.LEFT),
        Limb(12, 14, Side.RIGHT), Limb(14, 16, Side.RIGHT), Limb(16, 22, Side.RIGHT), Limb(16, 20, Side.RIGHT), Limb(16, 18, Side.RIGHT),
        Limb(23, 25, Side.LEFT), Limb(25, 27, Side.LEFT), Limb(27, 29, Side.LEFT), Limb(29, 31, Side.LEFT), Limb(27, 31, Side.LEFT),
        Limb(24, 26, Side.RIGHT), Limb(26, 28, Side.RIGHT), Limb(28, 30, Side.RIGHT), Limb(30, 32, Side.RIGHT), Limb(28, 32, Side.RIGHT),
    )

    /** the dots: the nose, then from the shoulders down (odd indices are the left side) */
    val joints: List<Pair<Int, Side>> = listOf(NOSE to Side.CENTER) + (11..32).map { it to if (it % 2 == 1) Side.LEFT else Side.RIGHT }
}

/**
 * Decides which landmarks are sure enough to draw and to measure. The model always returns all 33 points and guesses
 * the covered ones; a guess also pulls its neighbours out of place, so those must be surer. Showing a point takes
 * more confidence than keeping it, so points near the limit do not blink.
 */
class JointGate {
    private var shown = List(Skeleton.COUNT) { false }

    fun update(points: List<PosePoint>): List<Boolean> {
        val confidence = points.map { if (it.x in -MARGIN..1 + MARGIN && it.y in -MARGIN..1 + MARGIN) it.confidence else 0f }
        shown = points.indices.map { i ->
            val besideGuess = neighbours[i].any { confidence[it] < KEEP }
            confidence[i] >= (if (shown[i]) KEEP else SHOW) + (if (besideGuess) BESIDE_GUESS else 0f)
        }
        return shown
    }

    fun reset() { shown = List(Skeleton.COUNT) { false } }

    private companion object {
        // chosen in the Pose Tracker app by comparing with a second pose model on 35 boxing and gym clips
        const val SHOW = 0.5f
        const val KEEP = 0.3f
        const val BESIDE_GUESS = 0.3f
        const val MARGIN = 0.1f
        val neighbours: List<List<Int>> = List(Skeleton.COUNT) { i ->
            Skeleton.limbs.mapNotNull { when (i) { it.from -> it.to; it.to -> it.from; else -> null } }
        }
    }
}

/** Maps landmark coordinates (0 to 1) onto a view showing the whole image centred (the preview's FIT_CENTER). */
class FitTransform(imageWidth: Int, imageHeight: Int, viewWidth: Float, viewHeight: Float, private val mirrored: Boolean) {
    private val scale = minOf(viewWidth / imageWidth, viewHeight / imageHeight)
    val width = imageWidth * scale
    val height = imageHeight * scale
    val left = (viewWidth - width) / 2
    val top = (viewHeight - height) / 2
    fun x(n: Float) = left + (if (mirrored) 1 - n else n) * width
    fun y(n: Float) = top + n * height
}
