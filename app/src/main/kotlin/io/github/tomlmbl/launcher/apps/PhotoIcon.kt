package io.github.tomlmbl.launcher.apps

/**
 * Tells a photo (a contact, an album cover) from a drawn icon: a mask keeps only a shape, and a photo has none. Pure
 * Kotlin, no Android API, so it can be tested off-device.
 */
object PhotoIcon {
    /** Colors that make a drawn icon: background, glyph, one accent and a shade. */
    private const val DRAWN_COLORS = 4
    /** Share of the icon those colors cover at least; the rest is antialiased edges. */
    private const val DRAWN_SHARE = 0.6f
    /** Share of opaque pixels below which the icon has a shape of its own. */
    private const val MIN_COVER = 0.75f

    /** [pixels] as ARGB, the whole icon. Colors are counted on 4 bits per channel, so noise does not multiply them. */
    fun isPhoto(pixels: IntArray): Boolean {
        val counts = HashMap<Int, Int>()
        var opaque = 0
        for (p in pixels) {
            if (p ushr 24 < 0xF0) continue
            opaque++
            counts.merge((p shr 20 and 0xF shl 8) or (p shr 12 and 0xF shl 4) or (p shr 4 and 0xF), 1, Int::plus)
        }
        if (opaque < pixels.size * MIN_COVER) return false
        return counts.values.sortedDescending().take(DRAWN_COLORS).sum() < opaque * DRAWN_SHARE
    }
}
