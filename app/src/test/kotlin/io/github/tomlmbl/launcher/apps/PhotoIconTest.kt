package io.github.tomlmbl.launcher.apps

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoIconTest {
    private val side = 48
    private fun icon(color: (Int, Int) -> Int) = IntArray(side * side) { color(it % side, it / side) }
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    private fun inDisc(x: Int, y: Int, radius: Int) = (x - 24) * (x - 24) + (y - 24) * (y - 24) < radius * radius

    @Test
    fun manyColorsAreAPhoto() = assertTrue(PhotoIcon.isPhoto(icon { x, y -> rgb(x * 5, y * 5, (x + y) * 2) }))

    @Test
    fun aGrayPhotoIsAPhoto() = assertTrue(PhotoIcon.isPhoto(icon { x, y -> ((x * 7 + y * 11) % 256).let { rgb(it, it, it) } }))

    @Test
    fun aGlyphOnAFlatBackgroundIsNot() =
        assertFalse(PhotoIcon.isPhoto(icon { x, y -> if (inDisc(x, y, 12)) rgb(255, 255, 255) else rgb(30, 90, 220) }))

    @Test
    fun aGlyphOnATransparentBackgroundIsNot() =
        assertFalse(PhotoIcon.isPhoto(icon { x, y -> if (inDisc(x, y, 14)) rgb(x * 5, y * 5, 90) else 0 }))

    @Test
    fun anEmptyIconIsNot() = assertFalse(PhotoIcon.isPhoto(IntArray(side * side)))
}
