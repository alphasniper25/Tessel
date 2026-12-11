package dev.david.tessel.design

/** Interface accent pairs from the approved theme swatches. Gameplay keeps its own Palette. */
enum class MenuTheme(val label: String, val accent: Int, val primary: Int) {
    ORIGINAL("Original TESSEL", 0xFFAAB4BF.toInt(), 0xFF657480.toInt()),
    ELECTRIC_BLUE("Electric Blue", 0xFF438AFF.toInt(), 0xFF2454A8.toInt()),
    EMBER_ORANGE("Ember Orange", 0xFFFF913D.toInt(), 0xFFA94D25.toInt()),
    SPECTRUM("Spectrum", 0xFFD2A8FF.toInt(), 0xFF54DECC.toInt()),
    VILLAIN_PURPLE("Villain Purple", 0xFFB85CFF.toInt(), 0xFF7135B0.toInt()),
    TECHNO_GREEN("Techno Green", 0xFFA8F75B.toInt(), 0xFF67BE4E.toInt()),
    NEON_CYAN("Neon Cyan", 0xFF22E6FF.toInt(), 0xFF2775E0.toInt());

    val ground = mix(0xFF17191D.toInt(), primary, .04f)
    val surface = mix(0xFF22262C.toInt(), primary, .055f)
    val raised = mix(0xFF292F36.toInt(), primary, .10f)
    val track = mix(0xFF292F36.toInt(), primary, .18f)
    val selection = mix(surface, accent, .18f)
    val line = mix(surface, accent, .21f)
    val onPrimary = if (menuContrast(WHITE, primary) >= 4.5) WHITE else 0xFF000000.toInt()
    // Buttons keep the approved fills. Small text on a tinted surface needs a lighter accent.
    val accentInk = readableAccent(accent, track, selection)
}

private fun readableAccent(accent: Int, track: Int, selection: Int): Int {
    for (step in 0..10) {
        val candidate = mix(accent, WHITE, step * .055f)
        if (menuContrast(candidate, track) >= 4.5 && menuContrast(candidate, selection) >= 4.5) return candidate
    }
    return WHITE
}

internal fun menuContrast(one: Int, two: Int): Double {
    fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val value = (color shr shift and 0xFF) / 255.0
            return if (value <= .04045) value / 12.92 else Math.pow((value + .055) / 1.055, 2.4)
        }
        return channel(16) * .2126 + channel(8) * .7152 + channel(0) * .0722
    }
    val a = luminance(one)
    val b = luminance(two)
    return (maxOf(a, b) + .05) / (minOf(a, b) + .05)
}
