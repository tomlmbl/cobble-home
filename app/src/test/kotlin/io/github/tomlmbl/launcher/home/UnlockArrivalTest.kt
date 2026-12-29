package io.github.tomlmbl.launcher.home

import androidx.compose.animation.core.LinearEasing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockArrivalTest {

    private val spec = UnlockArrival(durationMs = 800, startScale = 0.9f, alphaMs = 200, staggerMs = 25, startDelayMs = 50, easing = LinearEasing, pivotY = 0.9f)

    @Test
    fun elementsStartFromTheBottomOneAfterAnother() {
        assertEquals(0f, spec.progress(0f, 0), 0f)
        assertEquals(0.5f, spec.progress(400f, 0), 1e-6f)
        assertEquals(0f, spec.progress(25f, 1), 0f)
        assertEquals(0.5f, spec.progress(425f, 1), 1e-6f)
        assertEquals(1f, spec.progress(Float.MAX_VALUE, 10), 0f)
    }

    @Test
    fun totalCoversTheLastElement() {
        assertEquals(800 + 10 * 25, spec.totalMs(11))
        assertEquals(1f, spec.progress(spec.totalMs(11).toFloat(), 10), 0f)
        assertEquals(800, spec.totalMs(0))
    }

    @Test
    fun keyguardStillThereAtStartIsAnUnlock() {
        assertTrue(UnlockWatch().start(keyguardLocked = true, nowMs = 0))
    }

    @Test
    fun keyguardGoneJustBeforeStartIsAnUnlockOnce() {
        val watch = UnlockWatch()
        watch.observe(true)
        // Fingerprint on a dark screen: already gone when the screen turns on.
        watch.observe(false)
        assertTrue(watch.start(keyguardLocked = false, nowMs = 1_000))
        watch.unlocked(1_050)
        assertFalse(watch.start(keyguardLocked = false, nowMs = 1_200))
    }

    @Test
    fun unlockReportedJustBeforeStart() {
        val watch = UnlockWatch()
        watch.observe(true)
        watch.unlocked(1_000)
        assertTrue(watch.start(keyguardLocked = false, nowMs = 1_002))
    }

    @Test
    fun unlockIntoAnAppThenHomeIsAnOrdinaryReturn() {
        val watch = UnlockWatch()
        watch.observe(true)
        watch.unlocked(1_000)
        assertFalse(watch.start(keyguardLocked = false, nowMs = 3_500))
    }

    @Test
    fun startBehindTheKeyguardKeepsTheUnlockToCome() {
        val watch = UnlockWatch()
        watch.observe(true)
        watch.start(keyguardLocked = true, nowMs = 1_000)
        assertTrue(watch.start(keyguardLocked = false, nowMs = 5_000))
    }

    @Test
    fun lockedAgainDuringTheUnlock() {
        val watch = UnlockWatch()
        watch.observe(true)
        watch.unlocked(1_000)
        watch.observe(true)
        assertTrue(watch.start(keyguardLocked = false, nowMs = 1_600))
    }

    @Test
    fun noKeyguardSeenIsAnOrdinaryReturn() {
        val watch = UnlockWatch()
        watch.observe(false)
        watch.unlocked(1_000)
        assertFalse(watch.start(keyguardLocked = false, nowMs = 1_001))
    }
}
