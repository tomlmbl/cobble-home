package io.github.tomlmbl.launcher.home

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import io.github.tomlmbl.launcher.ui.GlassHomeMotion
import io.github.tomlmbl.launcher.ui.GlassScene
import io.github.tomlmbl.launcher.ui.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeReturnTest {

    private val eps = 0.001f

    @Test
    fun ownElementWinsOverAnEarlierOneOfTheSameApp() {
        assertEquals("0|a.b/.Two", returnMatch("0|a.b/.Two", listOf("0|a.b/.One", "0|a.b/.Two")))
    }

    @Test
    fun otherActivityReturnsToTheFirstElementOfItsApp() {
        assertEquals("0|a.b/.One", returnMatch("0|a.b/.Deep", listOf("0|x.y/.Main", "0|a.b/.One", "0|a.b/.Two")))
    }

    @Test
    fun anotherProfileOrALongerPackageIsNotTheSameApp() {
        assertNull(returnMatch("0|a.b/.Main", listOf("10|a.b/.Main", "0|a.b.c/.Main", "0|a/.Main")))
    }

    @Test
    fun openingBlursFromNothingToFull() {
        val spec = Tokens.homeLaunchBlurred
        assertEquals(0f, spec.blurShare(1f), eps)
        assertEquals(1f, spec.blurShare(0f), eps)
        assertTrue(spec.blurShare(0.5f) > 0.5f)
    }

    @Test
    fun returnLooksSettledOnlyOnceOpaqueSharpAndNearlyFullSize() {
        val spec = Tokens.homeReturn
        assertFalse(spec.looksSettled(0f))
        assertFalse(spec.looksSettled(0.5f))
        assertTrue(spec.looksSettled(0.8f))
        assertTrue(spec.looksSettled(1f))
    }

    @Test
    fun wallpaperBlurCoversTheScreenAndFollowsHomeOpacity() {
        val scene = GlassScene().apply { home = GlassHomeMotion(alpha = { 0.5f }, offsetY = { 0f }, arrival = { 1f }) }
        fun areas(blur: Float) = homeGlassAreas(
            scene, Tokens.unlockArrival, Tokens.homeLaunchBlurred, 0.5f, null, Rect(0f, 0f, 100f, 200f), IntSize(100, 200), blur,
        )
        assertTrue(areas(0f).isEmpty())
        val area = areas(0.8f).single()
        assertEquals(Rect(0f, 0f, 100f, 200f), area.rect)
        assertEquals(0.5f, area.alpha, eps)
        assertEquals(0.8f, area.blur, eps)
    }
}
