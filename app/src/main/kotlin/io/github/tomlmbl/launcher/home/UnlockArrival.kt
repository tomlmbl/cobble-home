package io.github.tomlmbl.launcher.home

import android.os.Build
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp

/**
 * Arrival of Home's elements one by one after an unlock, ranked from the bottom (0) upward; each one fades in over
 * [alphaMs] and grows from [startScale] along [easing] over [durationMs], [staggerMs] after the one below it.
 * The sequence starts [startDelayMs] after Home starts, when SystemUI begins showing it: at once up to Android 17, but
 * only at the end of the keyguard's exit since Android 17 QPR2 (390 to 410 ms measured), which would hide most fades. It then starts a little
 * earlier, so that Home is not empty when shown: the lowest elements are already fading in.
 * [UnlockWatch] decides when it
 * plays. Home started behind the keyguard (camera opened over it) plays it unseen, stops, and plays it again at the
 * unlock.
 */
class UnlockArrival(
    val durationMs: Int,
    val startScale: Float,
    val alphaMs: Int,
    val staggerMs: Int,
    val startDelayMs: Long,
    val easing: Easing,
    /** Height of the common scale center, as a fraction of the screen height, horizontally centered. */
    val pivotY: Float,
) {
    /** Progress (0 hidden, 1 in place) of the element of [rank], [elapsedMs] after the sequence starts. */
    fun progress(elapsedMs: Float, rank: Int): Float =
        ((elapsedMs - rank * staggerMs) / durationMs).coerceIn(0f, 1f)

    /** Opacity of an element at its arrival [progress]. */
    fun alpha(progress: Float): Float = (progress * durationMs / alphaMs).coerceIn(0f, 1f)

    /** Scale of an element at its arrival [progress], around the common center. */
    fun scale(progress: Float): Float = if (progress >= 1f) 1f else lerp(startScale, 1f, easing.transform(progress))

    /** Length of the sequence for [count] elements. */
    fun totalMs(count: Int): Int = (count - 1).coerceAtLeast(0) * staggerMs + durationMs
}

/** Start of the arrival after Home starts, set by when SystemUI shows Home after an unlock (see [UnlockArrival]). */
internal val unlockShownDelayMs: Long
    // 37.2 as a full SDK level: major version * 100000 + minor version.
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && Build.VERSION.SDK_INT_FULL >= 37_00_002) 280 else 50

/**
 * Tells whether Home starts because of an unlock. Up to Android 17, the keyguard still reports itself locked when Home
 * starts, for the whole exit animation. Since Android 17 QPR2 it is already gone by then, so a keyguard seen earlier
 * (Home stopping, screen off or on) is remembered until the next start. No single one of these moments is enough: with
 * a fingerprint on a dark screen, the keyguard is already gone when the screen turns on.
 *
 * The end of the unlock ([unlocked]) comes from a few ms before Home starts to some 50 ms after. An older one means the
 * unlock led to an app: a later return to Home is an ordinary one.
 */
class UnlockWatch {
    private var keyguardSeen = false
    private var unlockedAt: Long? = null

    /** Keyguard state read when Home stops or the screen turns off or on. */
    fun observe(keyguardLocked: Boolean) {
        if (!keyguardLocked) return
        keyguardSeen = true
        unlockedAt = null
    }

    /** The user is past the keyguard (`ACTION_USER_PRESENT`). */
    fun unlocked(nowMs: Long) {
        unlockedAt = nowMs
    }

    /** Home starts: true if this is an unlock. Behind the keyguard, what was seen is kept for the actual unlock. */
    fun start(keyguardLocked: Boolean, nowMs: Long): Boolean {
        if (keyguardLocked) {
            observe(true)
            return true
        }
        val unlock = keyguardSeen && unlockedAt.let { it == null || nowMs - it <= UNLOCK_WINDOW_MS }
        keyguardSeen = false
        unlockedAt = null
        return unlock
    }

    private companion object {
        const val UNLOCK_WINDOW_MS = 500L
    }
}

/**
 * Opacity and scale of one element from its arrival [progress]. Every element scales around the same point near the
 * bottom of the screen ([UnlockArrival.pivotY]), so that together they read as a single zoom rising from where the
 * unlock happens, rather than each growing in place. The scale is applied at draw time
 * only: layout, hence the bounds given to the gesture return, stays the final one.
 */
internal fun Modifier.arrive(spec: UnlockArrival, progress: () -> Float): Modifier = composed {
    // Common scale center in the element's own coordinates.
    var pivot by remember { mutableStateOf<Offset?>(null) }
    onGloballyPositioned { coordinates ->
        val root = coordinates.findRootCoordinates()
        pivot = coordinates.localPositionOf(root, Offset(root.size.width / 2f, root.size.height * spec.pivotY))
    }
        .graphicsLayer {
            alpha = spec.alpha(progress())
            // No offscreen buffer: it would be sized to the element and clip it while it is drawn away from its place.
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
        .drawWithContent {
            val p = progress()
            if (p >= 1f) drawContent()
            else scale(spec.scale(p), pivot ?: center) { this@drawWithContent.drawContent() }
        }
}
