package com.fitnesssupernova.data

/**
 * An ellipsoid making up (part of) a muscle, in body space.
 * Body space: metres, y up (0 = floor), +x = the body's left side, +z = front.
 * Rotation in degrees, applied X then Y then Z.
 */
data class Part(
    val x: Float, val y: Float, val z: Float,
    val rx: Float, val ry: Float, val rz: Float,
    val ax: Float = 0f, val ay: Float = 0f, val az: Float = 0f,
)

data class Muscle(
    val id: String,
    val name: String,
    val group: MuscleGroup,
    val parts: List<Part>,
    val subNames: List<String> = emptyList(),
    /** drawn on both sides of the body */
    val mirror: Boolean = true,
    /** lies under other muscles */
    val deep: Boolean = false,
)

enum class MuscleGroup(val label: String) {
    SHOULDERS("Shoulders"),
    CHEST("Chest"),
    BACK("Back"),
    LEGS("Legs and glutes"),
    ARMS("Arms and forearms"),
    CORE("Core and abdominal wall"),
    NECK("Neck and upper trapezius"),
}

private fun p(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, ax: Float = 0f, ay: Float = 0f, az: Float = 0f) =
    Part(x, y, z, rx, ry, rz, ax, ay, az)

object MuscleCatalog {
    val muscles: List<Muscle> = listOf(
        // Shoulders
        Muscle("delt_front", "Anterior deltoid", MuscleGroup.SHOULDERS,
            listOf(p(0.19f, 1.395f, 0.04f, 0.042f, 0.07f, 0.038f, az = -12f)), listOf("Front delt")),
        Muscle("delt_side", "Lateral deltoid", MuscleGroup.SHOULDERS,
            listOf(p(0.218f, 1.39f, 0f, 0.038f, 0.075f, 0.045f, az = -14f)), listOf("Side delt", "Middle deltoid")),
        Muscle("delt_rear", "Posterior deltoid", MuscleGroup.SHOULDERS,
            listOf(p(0.19f, 1.395f, -0.042f, 0.042f, 0.07f, 0.038f, az = -12f)), listOf("Rear delt")),
        Muscle("rotator_cuff", "Rotator cuff", MuscleGroup.SHOULDERS,
            listOf(p(0.115f, 1.33f, -0.075f, 0.065f, 0.045f, 0.025f, az = 10f)),
            listOf("Supraspinatus", "Infraspinatus", "Teres minor", "Subscapularis"), deep = true),

        // Chest
        Muscle("pec_upper", "Upper pectoralis", MuscleGroup.CHEST,
            listOf(p(0.075f, 1.365f, 0.09f, 0.072f, 0.035f, 0.035f, az = 8f)), listOf("Clavicular head")),
        Muscle("pec_mid", "Pectoralis major", MuscleGroup.CHEST,
            listOf(p(0.078f, 1.295f, 0.095f, 0.078f, 0.05f, 0.036f)), listOf("Sternal head", "Costal head")),
        Muscle("pec_minor", "Pectoralis minor", MuscleGroup.CHEST,
            listOf(p(0.09f, 1.33f, 0.068f, 0.045f, 0.03f, 0.02f, az = 25f)), deep = true),
        Muscle("serratus", "Serratus anterior", MuscleGroup.CHEST,
            listOf(p(0.145f, 1.21f, 0.055f, 0.028f, 0.07f, 0.03f, az = 8f))),

        // Back
        Muscle("lats", "Latissimus dorsi", MuscleGroup.BACK,
            listOf(p(0.105f, 1.2f, -0.075f, 0.068f, 0.13f, 0.033f, az = 12f)), listOf("Lats")),
        Muscle("traps_mid", "Middle trapezius", MuscleGroup.BACK,
            listOf(p(0.065f, 1.36f, -0.09f, 0.07f, 0.035f, 0.024f))),
        Muscle("traps_low", "Lower trapezius", MuscleGroup.BACK,
            listOf(p(0.042f, 1.26f, -0.092f, 0.038f, 0.08f, 0.02f, az = -15f))),
        Muscle("rhomboids", "Rhomboids", MuscleGroup.BACK,
            listOf(p(0.055f, 1.31f, -0.082f, 0.035f, 0.05f, 0.02f)), listOf("Rhomboid major", "Rhomboid minor"), deep = true),
        Muscle("teres_major", "Teres major", MuscleGroup.BACK,
            listOf(p(0.145f, 1.3f, -0.08f, 0.04f, 0.024f, 0.025f, az = -25f))),
        Muscle("erectors", "Erector spinae", MuscleGroup.BACK,
            listOf(p(0.032f, 1.1f, -0.088f, 0.028f, 0.15f, 0.03f)), listOf("Iliocostalis", "Longissimus", "Spinalis")),

        // Legs and glutes
        Muscle("glute_max", "Gluteus maximus", MuscleGroup.LEGS,
            listOf(p(0.075f, 0.93f, -0.085f, 0.082f, 0.09f, 0.06f))),
        Muscle("glute_med", "Gluteus medius", MuscleGroup.LEGS,
            listOf(p(0.13f, 1.0f, -0.045f, 0.045f, 0.05f, 0.045f, az = 15f)), listOf("Gluteus minimus")),
        Muscle("hip_flexors", "Hip flexors", MuscleGroup.LEGS,
            listOf(p(0.07f, 0.97f, 0.05f, 0.035f, 0.06f, 0.03f, az = 15f)), listOf("Iliopsoas", "Rectus femoris (hip)"), deep = true),
        Muscle("quads", "Quadriceps", MuscleGroup.LEGS,
            listOf(
                p(0.1f, 0.72f, 0.045f, 0.063f, 0.17f, 0.052f, az = 3f),
                p(0.072f, 0.575f, 0.045f, 0.035f, 0.06f, 0.038f),
            ), listOf("Rectus femoris", "Vastus lateralis", "Vastus medialis", "Vastus intermedius")),
        Muscle("hamstrings", "Hamstrings", MuscleGroup.LEGS,
            listOf(p(0.1f, 0.72f, -0.05f, 0.058f, 0.16f, 0.048f, az = 3f)), listOf("Biceps femoris", "Semitendinosus", "Semimembranosus")),
        Muscle("adductors", "Adductors", MuscleGroup.LEGS,
            listOf(p(0.045f, 0.76f, 0f, 0.035f, 0.13f, 0.048f, az = -6f)), listOf("Adductor magnus", "Adductor longus", "Gracilis")),
        Muscle("calves", "Gastrocnemius", MuscleGroup.LEGS,
            listOf(p(0.1f, 0.37f, -0.04f, 0.048f, 0.11f, 0.044f)), listOf("Calves")),
        Muscle("soleus", "Soleus", MuscleGroup.LEGS,
            listOf(p(0.1f, 0.26f, -0.028f, 0.044f, 0.09f, 0.034f)), deep = true),
        Muscle("tibialis", "Tibialis anterior", MuscleGroup.LEGS,
            listOf(p(0.112f, 0.3f, 0.032f, 0.022f, 0.12f, 0.024f))),

        // Arms and forearms
        Muscle("biceps", "Biceps brachii", MuscleGroup.ARMS,
            listOf(p(0.225f, 1.26f, 0.032f, 0.034f, 0.09f, 0.034f, az = -5f)), listOf("Long head", "Short head")),
        Muscle("brachialis", "Brachialis", MuscleGroup.ARMS,
            listOf(p(0.238f, 1.19f, 0.012f, 0.03f, 0.06f, 0.03f, az = -5f)), deep = true),
        Muscle("triceps", "Triceps brachii", MuscleGroup.ARMS,
            listOf(p(0.225f, 1.27f, -0.035f, 0.04f, 0.1f, 0.04f, az = -5f)), listOf("Long head", "Lateral head", "Medial head")),
        Muscle("brachioradialis", "Brachioradialis", MuscleGroup.ARMS,
            listOf(p(0.258f, 1.07f, 0.012f, 0.03f, 0.065f, 0.03f, az = -7f))),
        Muscle("forearm_flex", "Forearm flexors", MuscleGroup.ARMS,
            listOf(p(0.262f, 0.99f, 0.025f, 0.032f, 0.1f, 0.028f, az = -7f)), listOf("Wrist flexors", "Grip")),
        Muscle("forearm_ext", "Forearm extensors", MuscleGroup.ARMS,
            listOf(p(0.27f, 0.99f, -0.02f, 0.032f, 0.1f, 0.028f, az = -7f)), listOf("Wrist extensors")),

        // Core
        Muscle("abs", "Rectus abdominis", MuscleGroup.CORE,
            listOf(
                p(0.034f, 1.17f, 0.1f, 0.034f, 0.06f, 0.024f),
                p(0.032f, 1.03f, 0.096f, 0.032f, 0.07f, 0.024f),
            ), listOf("Six-pack")),
        Muscle("obliques", "Obliques", MuscleGroup.CORE,
            listOf(p(0.115f, 1.08f, 0.06f, 0.038f, 0.09f, 0.045f, az = 6f)), listOf("External oblique", "Internal oblique")),
        Muscle("transverse", "Transversus abdominis", MuscleGroup.CORE,
            listOf(p(0.065f, 1.07f, 0.07f, 0.07f, 0.1f, 0.02f)), deep = true),
        Muscle("ql", "Quadratus lumborum", MuscleGroup.CORE,
            listOf(p(0.065f, 1.04f, -0.06f, 0.03f, 0.06f, 0.025f)), deep = true),

        // Neck and upper trapezius
        Muscle("traps_upper", "Upper trapezius", MuscleGroup.NECK,
            listOf(p(0.075f, 1.46f, -0.035f, 0.07f, 0.035f, 0.035f, az = -22f))),
        Muscle("scm", "Sternocleidomastoid", MuscleGroup.NECK,
            listOf(p(0.036f, 1.525f, 0.03f, 0.017f, 0.062f, 0.018f, ax = 25f, az = -16f))),
        Muscle("neck_ext", "Neck extensors", MuscleGroup.NECK,
            listOf(p(0.024f, 1.54f, -0.04f, 0.024f, 0.06f, 0.024f)), listOf("Splenius capitis", "Semispinalis")),
        Muscle("neck_flex", "Deep neck flexors", MuscleGroup.NECK,
            listOf(p(0.015f, 1.53f, 0.012f, 0.016f, 0.05f, 0.016f)), listOf("Longus colli", "Longus capitis"), deep = true),
    )

    private val byId = muscles.associateBy { it.id }
    fun get(id: String): Muscle? = byId[id]
    fun name(id: String): String = byId[id]?.name ?: id
    fun inGroup(g: MuscleGroup) = muscles.filter { it.group == g }
    val groups = MuscleGroup.entries
}
