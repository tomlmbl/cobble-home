package io.github.tomlmbl.launcher.home

import io.github.tomlmbl.launcher.context.Dock
import io.github.tomlmbl.launcher.context.Profile
import io.github.tomlmbl.launcher.ui.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class ProfileSwipeTest {

    private val three = listOf(Profile.WORK, Profile.HOME, Profile.OUT)

    @Test
    fun leftIsNextAndRightIsPreviousInALoop() {
        assertEquals(Profile.HOME, ProfileSwipe.target(three, Profile.WORK, -1))
        assertEquals(Profile.OUT, ProfileSwipe.target(three, Profile.WORK, 1))
        assertEquals(Profile.WORK, ProfileSwipe.target(three, Profile.OUT, -1))
        three.forEach { from -> assertEquals(from, ProfileSwipe.target(three, ProfileSwipe.target(three, from, -1), 1)) }
    }

    @Test
    fun aProfileOutsideTheSelectionStays() = assertEquals(Profile.TRAVEL, ProfileSwipe.target(three, Profile.TRAVEL, -1))

    @Test
    fun aShortSlowSwipeChangesNothing() {
        assertFalse(ProfileSwipe.commits(Tokens.profileSwipeCommit - 0.01f, 0f))
        assertTrue(ProfileSwipe.commits(Tokens.profileSwipeCommit, 0f))
    }

    @Test
    fun aFlingDecidesAloneInItsDirection() {
        assertTrue(ProfileSwipe.commits(0.1f, Tokens.profileSwipeFling + 1f))
        assertFalse(ProfileSwipe.commits(0.9f, -Tokens.profileSwipeFling - 1f))
    }

    @Test
    fun theWaveStartsWhereTheFingerComesFrom() {
        assertEquals(listOf(0, 1, 2), List(Dock.SIZE) { ProfileSwipe.rank(it, 1) })
        assertEquals(listOf(2, 1, 0), List(Dock.SIZE) { ProfileSwipe.rank(it, -1) })
    }

    @Test
    fun theIconFollowsTheFingerThenEasesWithoutAStep() {
        assertEquals(0.5f, ProfileSwipe.followed(0.5f), 0f)
        assertEquals(ProfileSwipe.followed(0.7999f), ProfileSwipe.followed(0.8f), 1e-3f)
        var last = 0f
        for (i in 1..300) ProfileSwipe.followed(i / 100f).let { assertTrue(it > last || i > 250); last = it }
        assertTrue(last in 1f..1.0601f)
        // The spring takes over at the speed the icon was shown to move at.
        for (at in listOf(0.3f, 0.9f, 1.2f)) {
            assertEquals((ProfileSwipe.followed(at + 0.001f) - ProfileSwipe.followed(at)) / 0.001f, ProfileSwipe.followedSpeed(at), 0.02f)
        }
    }

    @Test
    fun aTrailReplaysTheSameMovementLate() {
        val trail = Trail()
        val movement = { t: Long -> t * t / 1000f }
        assertEquals(0f, trail.at(10L), 0f)
        for (t in 100L..200L step 10) trail.add(t, movement(t))
        assertEquals(0f, trail.at(99L), 0f)
        assertEquals(movement(160L), trail.at(200L - 40L), 1e-4f)
        assertEquals((movement(160L) + movement(170L)) / 2, trail.at(165L), 1e-3f)
        assertEquals(movement(200L), trail.at(500L), 1e-4f)
    }

    @Test
    fun aFingerHeldForLongLosesNothing() {
        val trail = Trail()
        for (t in 0L..2_000L step 10) trail.add(t, if (t < 50L) t / 100f else 0.5f)
        assertEquals(0.5f, trail.at(100L), 0f)
    }

    @Test
    fun aTrailIsStillOnceItsLastValueHasBeenShownLongEnough() {
        val trail = Trail()
        trail.add(0L, 0.2f)
        trail.add(10L, 0.5f)
        for (t in 20L..60L step 10) trail.add(t, 0.5f)
        assertFalse(trail.still(5L))
        assertTrue(trail.still(10L))
    }

    @Test
    fun anIconRolledAllTheWayIsOutOfItsDisc() {
        val at = ProfileSwipe.onCircle(Tokens.dockRollDegrees)
        // Half diagonal of a glyph filling its 24 dp box: its nearest corner is past the disc's edge.
        assertTrue(hypot(at.x, at.y) > Tokens.dockIconSize.value / 2 + 12f)
        assertEquals(-at.x, ProfileSwipe.onCircle(-Tokens.dockRollDegrees).x, 1e-3f)
    }

    @Test
    fun theDiscGivesWayToTheRingOnlyWhenOneSideIsEmpty() {
        assertEquals(1f, discShare(from = true, to = true, progress = 0.5f), 0f)
        assertEquals(0f, discShare(from = false, to = false, progress = 0.5f), 0f)
        assertEquals(0.25f, discShare(from = false, to = true, progress = 0.25f), 1e-4f)
        assertEquals(0.75f, discShare(from = true, to = false, progress = 0.25f), 1e-4f)
    }
}
