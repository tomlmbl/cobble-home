package io.github.tomlmbl.launcher.home

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.util.lerp
import io.github.tomlmbl.launcher.context.Dock
import io.github.tomlmbl.launcher.context.Profile
import io.github.tomlmbl.launcher.ui.Tokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    /**
     * Roll for a finger at [course] (1: full course). Past [EASE_FROM] it pulls less and less, up to 1.06: no dead stop
     * at the end.
     */
    fun followed(course: Float): Float = if (course < EASE_FROM) course else EASE_FROM + EASE_ROOM * (1f - exp(-(course - EASE_FROM) / EASE_ROOM))

    /** Speed of [followed] for a finger moving at 1 course per second. */
    fun followedSpeed(course: Float): Float = if (course < EASE_FROM) 1f else exp(-(course - EASE_FROM) / EASE_ROOM)

    /** Offset in dp of an icon tilted by [degrees] on the rolling circle, whose lowest point is out of the disc. */
    fun onCircle(degrees: Float): Offset {
        val angle = degrees * PI.toFloat() / 180f
        val radius = Tokens.dockRollRadius.value
        return Offset(radius * sin(angle), radius * (1f - cos(angle)))
    }

    private const val EASE_FROM = 0.8f
    private const val EASE_ROOM = 0.26f
}

/** A movement's values over its last moments, to replay it late. Times in nanoseconds, increasing. */
internal class Trail {
    private val times = ArrayDeque<Long>()
    private val values = ArrayDeque<Float>()
    /** Whether the start is forgotten: before what is left, the movement was already under way. */
    private var cut = false

    fun clear() {
        cut = false
        times.clear()
        values.clear()
    }

    fun add(time: Long, value: Float) {
        if (times.isNotEmpty() && times.last() == time) values[values.lastIndex] = value
        else {
            times.addLast(time)
            values.addLast(value)
        }
        while (times.size > SIZE) {
            cut = true
            times.removeFirst()
            values.removeFirst()
        }
    }

    /** Value at [time], between two known ones; 0 before the movement, its last value after it. */
    fun at(time: Long): Float {
        if (times.isEmpty() || (time < times.first() && !cut)) return 0f
        for (i in times.lastIndex downTo 1) if (times[i - 1] <= time) {
            return if (time >= times[i]) values[i]
            else lerp(values[i - 1], values[i], (time - times[i - 1]).toFloat() / (times[i] - times[i - 1]))
        }
        return values.first()
    }

    /** Whether nothing has changed from [time] on. */
    fun still(time: Long): Boolean = at(time) == (values.lastOrNull() ?: 0f) && times.indices.all { times[it] < time || values[it] == values.last() }

    private companion object {
        /** Over 100 ms at 240 frames per second: longer than the last slot's delay. */
        const val SIZE = 64
    }
}

/** Springs to a hundredth of the default threshold: a switch ends without a visible jump. */
private fun SpringSpec<Float>.fine() = spring(dampingRatio, stiffness, visibilityThreshold = 0.0001f)
private val spatialFast = Tokens.spatialFast<Float>().fine()
private val effectsDefault = Tokens.effectsDefault<Float>().fine()
private val effectsFast = Tokens.effectsFast<Float>().fine()
private val momentum = Tokens.dockRollSpring.fine()

/** The system's duration scale, which stretches the animations. */
private suspend fun durationScale() = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f

/** Waits [ms], stretched like the animations. */
private suspend fun pause(ms: Int) = delay((ms * durationScale()).toLong())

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

    open suspend fun rest(profile: Profile) {
        leaving = null
        current = SwitchFace(profile)
        squeeze.snapTo(0f)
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
 * - [drag] then [release], a swipe on the pill: the icons roll in their disc in the direction of the finger. There is
 *   one movement, the finger's, then a spring that takes over at its position and speed; each slot replays it a little
 *   later than the one before. The wave is only that delay, and the overshoot the gesture's own momentum.
 * A slot with the same app in both profiles stays still. With animations off, everything is immediate.
 */
class DockSwitch(initial: Profile, private val scope: CoroutineScope) {

    /**
     * A swipe from [from] toward [to]; [held]: share of the course under the finger, past 1 beyond it. [still]:
     * animations are off, nothing follows the finger.
     */
    class Swipe(val direction: Int, val from: Profile, val to: Profile, val held: Float, val still: Boolean)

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

    /** Roll of the swipe and shift of what it drags along (dp), over time; signed, positive to the right. */
    private val rolls = Trail()
    private val shifts = Trail()
    /** Time of the frame shown, and delay from one slot to the next. */
    private var now by mutableLongStateOf(0L)
    private var lag = 0L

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
        val starts = !dragging
        if (starts) {
            dragging = true
            dragged = 0f
        }
        dragged += delta
        val direction = if (dragged < 0f) -1 else 1
        swipe = Swipe(
            direction, shown, ProfileSwipe.target(profiles, shown, direction),
            held = abs(dragged) / Tokens.profileSwipeCourse.value, still = !ValueAnimator.areAnimatorsEnabled(),
        )
        if (starts) {
            job?.cancel()
            rolls.clear()
            shifts.clear()
            job = scope.launch {
                lag = (Tokens.dockRollLagMs * 1_000_000L * durationScale()).toLong()
                // Every frame, even with the finger still: the late slots catch up with it.
                while (dragging) withFrameNanos { time ->
                    val at = swipe ?: return@withFrameNanos
                    val roll = at.direction * ProfileSwipe.followed(at.held)
                    show(time, roll, roll * Tokens.dockRollDrag)
                }
            }
        }
    }

    /** The finger leaves at [velocity] dp per second: the switch goes on, or comes back. Returns the profile chosen. */
    fun release(velocity: Float): Profile? {
        if (!dragging) return null
        dragging = false
        val at = swipe ?: return null
        val chosen = ProfileSwipe.commits(at.held, velocity * at.direction) && at.to != at.from
        if (chosen) shown = at.to
        job?.cancel()
        job = scope.launch {
            if (!at.still) {
                val start = at.direction * ProfileSwipe.followed(at.held)
                val speed = (velocity / Tokens.profileSwipeCourse.value).coerceIn(-Tokens.profileSwipeMaxSpeed, Tokens.profileSwipeMaxSpeed) *
                    ProfileSwipe.followedSpeed(at.held)
                val roll = AnimationState(start, speed)
                val shift = AnimationState(start * Tokens.dockRollDrag, speed * Tokens.dockRollDrag)
                coroutineScope {
                    launch { shift.animateTo(0f, momentum) }
                    roll.animateTo(if (chosen) at.direction.toFloat() else 0f, momentum) { show(lastFrameTimeNanos, value, shift.value) }
                }
                // The last slot is still on its way.
                val end = now + lag * (Dock.SIZE - 1)
                while (now < end) withFrameNanos { show(it, roll.value, shift.value) }
            }
            settle(shown)
        }
        return at.to.takeIf { chosen }
    }

    private fun show(time: Long, roll: Float, shift: Float) {
        rolls.add(time, roll)
        shifts.add(time, shift)
        // Nothing left to catch up: no new frame.
        if (!dragging || !rolls.still(now - lag * (Dock.SIZE - 1))) now = time
    }

    /** Progress of the swipe's roll in slot [index]: 0 on the leaving app, 1 on the entering one. */
    fun roll(index: Int): Float = replay(rolls) { ProfileSwipe.rank(index, it) }

    /** Shift of slot [index], in dp to the right. */
    fun shove(index: Int): Float = replay(shifts) { ProfileSwipe.rank(index, it) } * (swipe?.direction ?: 1)

    /** Same for the pill, right under the finger. */
    fun pillRoll(): Float = replay(rolls) { 0 }
    fun pillShove(): Float = replay(shifts) { 0 } * (swipe?.direction ?: 1)

    /** Value of [trail] along the swipe, as late as the rank says. */
    private inline fun replay(trail: Trail, rank: (Int) -> Int): Float {
        val s = swipe ?: return 0f
        if (s.still) return 0f
        val value = trail.at(now - lag * rank(s.direction)) * s.direction
        // Finger back past its start: what is left of the other direction is not this swipe's.
        return if (dragging) value.coerceAtLeast(0f) else value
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
