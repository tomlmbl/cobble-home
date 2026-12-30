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
        for (direction in listOf(-1, 1)) {
            val shares = List(Dock.SIZE) { ProfileSwipe.slotShare(ProfileSwipe.rank(it, direction), 0.5f) }
            assertEquals(if (direction > 0) shares.sortedDescending() else shares.sorted(), shares)
            assertEquals(Dock.SIZE, shares.distinct().size)
        }
    }

    @Test
    fun allSlotsStartAndEndTogether() = repeat(Dock.SIZE) { rank ->
        assertEquals(0f, ProfileSwipe.slotShare(rank, 0f), 1e-4f)
        assertEquals(1f, ProfileSwipe.slotShare(rank, 1f), 1e-4f)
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
