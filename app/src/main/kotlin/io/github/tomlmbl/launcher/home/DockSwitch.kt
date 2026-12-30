package io.github.tomlmbl.launcher.home

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.util.lerp
import io.github.tomlmbl.launcher.context.Dock
import io.github.tomlmbl.launcher.context.Profile
import io.github.tomlmbl.launcher.ui.Tokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Rules of a swipe on the profile pill, without state. A direction is 1 to the right, -1 to the left. */
internal object ProfileSwipe {
    /** Profile reached from [from]: the next one to the left, the previous one to the right, in a loop. */
    fun target(profiles: List<Profile>, from: Profile, direction: Int): Profile {
        val at = profiles.indexOf(from)
        return if (at < 0) from else profiles[(at - direction).mod(profiles.size)]
    }

    /** Release at [progress] of the course, [velocity] in dp per second along the swipe: true to switch. */
    fun commits(progress: Float, velocity: Float): Boolean = when {
        velocity > Tokens.profileSwipeFling -> true
        velocity < -Tokens.profileSwipeFling -> false
        else -> progress >= Tokens.profileSwipeCommit
    }

    /** Order of slot [index] in the wave: it starts on the side the finger comes from. */
    fun rank(index: Int, direction: Int): Int = if (direction > 0) index else Dock.SIZE - 1 - index

    /** Roll of the slot of [rank] when the finger is at [progress]: slot after slot, all at 0 then all at 1. */
    fun slotShare(rank: Int, progress: Float): Float {
        val spread = (Dock.SIZE - 1) * ROLL_LAG
        return (progress * (1f + spread) - rank * ROLL_LAG).coerceIn(0f, 1f)
    }

    /** Offset in dp of an icon tilted by [degrees] on the rolling circle, whose lowest point is out of the disc. */
    fun onCircle(degrees: Float): Offset {
        val angle = degrees * PI.toFloat() / 180f
        val radius = Tokens.dockRollRadius.value
        return Offset(radius * sin(angle), radius * (1f - cos(angle)))
    }

    private const val ROLL_LAG = 0.15f
}

/** Springs to a hundredth of the default threshold: a switch ends without a visible jump. */
private fun SpringSpec<Float>.fine() = spring(dampingRatio, stiffness, visibilityThreshold = 0.0001f)
private val spatialFast = Tokens.spatialFast<Float>().fine()
private val spatialDefault = Tokens.spatialDefault<Float>().fine()
private val spatialSlow = Tokens.spatialSlow<Float>().fine()
private val effectsDefault = Tokens.effectsDefault<Float>().fine()
private val effectsFast = Tokens.effectsFast<Float>().fine()

/** Waits [ms], stretched like the animations by the system's duration scale. */
private suspend fun pause(ms: Int) = delay((ms * (currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f)).toLong())

/** Icon or name of [profile] in a slot or in the pill. */
class SwitchFace(profile: Profile, alpha: Float = 1f, scale: Float = 1f) {
    var profile by mutableStateOf(profile)
    val alpha = Animatable(alpha)
    val scale = Animatable(scale)
}

/** What tightens and changes face: a dock slot, or the pill. */
sealed class SwitchPart(profile: Profile) {
    var current by mutableStateOf(SwitchFace(profile))
        protected set
    /** Face going away, under [current]. */
    var leaving by mutableStateOf<SwitchFace?>(null)
        protected set
    /** 0 at rest, 1 tight; slightly below 0 as it relaxes. */
    val squeeze = Animatable(0f)
    /** Roll to the other profile of a swipe, once released: 0 not started, 1 done. */
    val roll = Animatable(0f)
    /** Shift in dp along the swipe, once released. */
    val shove = Animatable(0f)

    open suspend fun rest(profile: Profile) {
        leaving = null
        current = SwitchFace(profile)
        squeeze.snapTo(0f)
        roll.snapTo(0f)
        shove.snapTo(0f)
    }

    /** Same content in [to]: nothing moves, except what a previous switch left unfinished. */
    suspend fun keep(to: Profile) = coroutineScope {
        current.profile = to
        launch { squeeze.animateTo(0f, spatialFast) }
        launch { current.scale.animateTo(1f, spatialFast) }
        launch { current.alpha.animateTo(1f, effectsDefault) }
        leaving?.let { launch { it.alpha.animateTo(0f, effectsFast); leaving = null } }
    }

    /** Tightens, changes face at its tightest, then relaxes a little past its size. [scaled]: the faces change size. */
    protected suspend fun tighten(to: Profile, scaled: Boolean) = coroutineScope {
        val old = current
        val new = SwitchFace(to, alpha = 0f, scale = if (scaled) Tokens.dockSwitchFaceIn else 1f)
        leaving = old
        current = new
        launch { squeeze.animateTo(1f, spatialFast) }
        launch {
            pause(Tokens.dockSwitchOutDelayMs)
            if (scaled) launch { old.scale.animateTo(Tokens.dockSwitchFaceOut, effectsFast) }
            old.alpha.animateTo(0f, effectsFast)
        }
        launch {
            pause(Tokens.dockSwitchInDelayMs)
            if (scaled) launch { new.scale.animateTo(1f, spatialFast) }
            new.alpha.animateTo(1f, effectsDefault)
        }
        launch {
            pause(Tokens.dockSwitchHoldMs)
            squeeze.animateTo(0f, spatialFast, initialVelocity = -Tokens.dockSwitchKick)
        }
    }
}

class SlotSwitch(profile: Profile) : SwitchPart(profile) {
    suspend fun change(to: Profile) {
        tighten(to, scaled = true)
        leaving = null
    }
}

class PillSwitch(profile: Profile) : SwitchPart(profile) {
    /** Width from [widthFrom] (pixels) to that of the current name: 0 to 1. */
    val width = Animatable(1f)
    var widthFrom by mutableFloatStateOf(0f)

    override suspend fun rest(profile: Profile) {
        super.rest(profile)
        width.snapTo(1f)
    }

    suspend fun change(to: Profile, from: Float) {
        coroutineScope {
            widthFrom = from
            width.snapTo(0f)
            launch { pause(Tokens.pillSwitchWidthDelayMs); width.animateTo(1f, spatialFast) }
            tighten(to, scaled = false)
        }
        leaving = null
    }
}

/**
 * Profile switch of the dock and its pill. The three discs never leave their place: only what they show changes.
 * - [change], from the profile sheet or a signal, which have no direction: each disc tightens toward the rounded square
 *   of the touch feedback, changes app at its tightest and relaxes, slot after slot from the left.
 * - [drag] then [release], a swipe on the pill: the icons roll in their disc in the direction of the finger.
 * A slot with the same app in both profiles stays still. With animations off, everything is immediate.
 */
class DockSwitch(initial: Profile, private val scope: CoroutineScope) {

    /**
     * A swipe from [from] toward [to]; [held]: progress under the finger, null once released. [still]: animations are
     * off, nothing follows the finger.
     */
    class Swipe(val direction: Int, val from: Profile, val to: Profile, val held: Float?, val still: Boolean)

    /** Profile shown, or being switched to; follows a released swipe before the configuration is written. */
    var shown by mutableStateOf(initial)
        private set
    val slots = List(Dock.SIZE) { SlotSwitch(initial) }
    val pill = PillSwitch(initial)
    var swipe by mutableStateOf<Swipe?>(null)
        private set

    /** App shown by a profile in a slot; null for "+". */
    var appAt: (Profile, Int) -> String? = { _, _ -> null }
    /** Width in pixels at which the pill is drawn. */
    var pillWidth: () -> Float = { 0f }

    private var job: Job? = null
    private var dragging = false
    private var dragged = 0f

    fun change(to: Profile) {
        if (to == shown) return
        val before = shown
        shown = to
        job?.cancel()
        job = scope.launch {
            if (!ValueAnimator.areAnimatorsEnabled()) return@launch settle(to)
            if (swipe != null) settle(before)
            launch { pill.change(to, pillWidth()) }
            slots.forEachIndexed { index, slot ->
                launch {
                    if (appAt(slot.current.profile, index) == appAt(to, index)) slot.keep(to)
                    else {
                        pause(index * Tokens.dockSwitchStaggerMs)
                        slot.change(to)
                    }
                }
            }
        }
    }

    /** The finger moves by [delta] dp on the pill; [profiles]: the chosen ones, in order. */
    fun drag(delta: Float, profiles: List<Profile>) {
        if (!dragging) {
            dragging = true
            dragged = 0f
            job?.cancel()
        }
        dragged += delta
        val direction = if (dragged < 0f) -1 else 1
        val held = (abs(dragged) / Tokens.profileSwipeCourse.value).coerceAtMost(1f)
        swipe = Swipe(direction, shown, ProfileSwipe.target(profiles, shown, direction), held, !ValueAnimator.areAnimatorsEnabled())
    }

    /** The finger leaves at [velocity] dp per second: the switch goes on, or comes back. Returns the profile chosen. */
    fun release(velocity: Float): Profile? {
        dragging = false
        val at = swipe ?: return null
        val held = at.held ?: return null
        val along = velocity * at.direction
        val chosen = ProfileSwipe.commits(held, along) && at.to != at.from
        val speed = (along / Tokens.profileSwipeCourse.value).coerceIn(-Tokens.profileSwipeMaxSpeed, Tokens.profileSwipeMaxSpeed)
        val goal = if (chosen) 1f else 0f
        if (chosen) shown = at.to
        job?.cancel()
        job = scope.launch {
            if (!at.still) {
                slots.forEachIndexed { i, slot ->
                    slot.rest(at.from)
                    slot.roll.snapTo(ProfileSwipe.slotShare(ProfileSwipe.rank(i, at.direction), held))
                    slot.shove.snapTo(Tokens.dockRollLean * slot.roll.value)
                }
                pill.rest(at.from)
                pill.roll.snapTo(held)
                pill.shove.snapTo(Tokens.pillRollLean * held)
                swipe = Swipe(at.direction, at.from, at.to, held = null, still = false)
                coroutineScope {
                    launch { pill.roll.animateTo(goal, spatialDefault, speed) }
                    launch { pill.shove.animateTo(0f, spatialFast) }
                    slots.forEachIndexed { i, slot ->
                        launch {
                            val share = slot.roll.value
                            // The further the finger went, the less the wave has left to stagger.
                            pause((ProfileSwipe.rank(i, at.direction) * Tokens.dockSwitchStaggerMs * (1f - (held * 2.5f).coerceAtMost(1f))).toInt())
                            launch { slot.shove.animateTo(0f, spatialFast, if (chosen) Tokens.dockRollPush * (1f - share) else 0f) }
                            slot.roll.animateTo(goal, spatialSlow, if (share > 0f && share < 1f) speed else 0f)
                        }
                    }
                }
            }
            settle(shown)
        }
        return at.to.takeIf { chosen }
    }

    /** Roll of slot [index]: under the finger, then on its own. */
    fun roll(index: Int): Float {
        val s = swipe ?: return 0f
        return if (s.still) 0f else s.held?.let { ProfileSwipe.slotShare(ProfileSwipe.rank(index, s.direction), it) } ?: slots[index].roll.value
    }

    /** Shift of slot [index] along the swipe, in dp. */
    fun shove(index: Int): Float {
        val s = swipe ?: return 0f
        return s.direction * if (s.held != null) Tokens.dockRollLean * roll(index) else slots[index].shove.value
    }

    fun pillRoll(): Float {
        val s = swipe ?: return 0f
        return if (s.still) 0f else s.held ?: pill.roll.value
    }

    fun pillShove(): Float {
        val s = swipe ?: return 0f
        return s.direction * if (s.held != null) Tokens.pillRollLean * pillRoll() else pill.shove.value
    }

    /** Everything in place on [profile]. */
    private suspend fun settle(profile: Profile) {
        slots.forEach { it.rest(profile) }
        pill.rest(profile)
        swipe = null
    }
}

/** Share of the disc (the rest is the ring of an empty slot) while [from] gives way to [to] at [progress]. */
internal fun discShare(from: Boolean, to: Boolean, progress: Float): Float = lerp(if (from) 1f else 0f, if (to) 1f else 0f, progress.coerceIn(0f, 1f))
