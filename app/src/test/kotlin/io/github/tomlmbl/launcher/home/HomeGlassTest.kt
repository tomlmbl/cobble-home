package io.github.tomlmbl.launcher.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.tomlmbl.launcher.ui.GlassArea
import io.github.tomlmbl.launcher.ui.GlassGroup
import io.github.tomlmbl.launcher.ui.GlassHomeMotion
import io.github.tomlmbl.launcher.ui.GlassMotion
import io.github.tomlmbl.launcher.ui.GlassPlacement
import io.github.tomlmbl.launcher.ui.GlassRegions
import io.github.tomlmbl.launcher.ui.GlassScene
import io.github.tomlmbl.launcher.ui.GlassSource
import io.github.tomlmbl.launcher.ui.HomeReveal
import io.github.tomlmbl.launcher.ui.Tokens
import io.github.tomlmbl.launcher.ui.contactDiscArea
import io.github.tomlmbl.launcher.ui.contactRowArea
import io.github.tomlmbl.launcher.ui.glassAreas
import io.github.tomlmbl.launcher.ui.joinedAreas
import io.github.tomlmbl.launcher.ui.moved
import io.github.tomlmbl.launcher.ui.sheetArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class HomeGlassTest {

    private val eps = 0.001f
    /** Placed with its top-left corner at [bounds]' and its size, unscaled. */
    private fun GlassSource.at(bounds: Rect) = apply { placement = GlassPlacement(bounds.topLeft, bounds.size) }
    private fun assertArea(expected: GlassArea, actual: GlassArea) {
        assertEquals(expected.rect.left, actual.rect.left, eps)
        assertEquals(expected.rect.top, actual.rect.top, eps)
        assertEquals(expected.rect.right, actual.rect.right, eps)
        assertEquals(expected.rect.bottom, actual.rect.bottom, eps)
        expected.radii.zip(actual.radii).forEach { (e, a) -> assertEquals(e, a, eps) }
        assertEquals(expected.alpha, actual.alpha, eps)
    }

    @Test
    fun cornersAreClampedToHalfTheShorterSide() {
        val area = GlassArea.of(Rect(0f, 0f, 100f, 40f), listOf(30f, 10f, -1f, 20f))
        assertEquals(listOf(20f, 10f, 0f, 20f), area.radii)
    }

    @Test
    fun noMotionKeepsTheArea() {
        val area = GlassArea.of(Rect(10f, 20f, 110f, 80f), List(4) { 12f })
        assertArea(area, area.moved(GlassMotion()))
    }

    @Test
    fun arrivalScalesFirstThenOffsetThenReveal() {
        val area = GlassArea.of(Rect(100f, 100f, 200f, 150f), List(4) { 10f })
        val moved = area.moved(
            GlassMotion(
                arrivalScale = 0.5f, arrivalAlpha = 0.5f, arrivalPivot = Offset(100f, 100f),
                offsetY = 10f, homeAlpha = 0.5f,
                revealScale = 2f, revealPivot = Offset(0f, 0f), revealAlpha = 0.5f,
            )
        )
        // Arrival: (100, 100, 150, 125), corners 5; offset: (100, 110, 150, 135); reveal: (200, 220, 300, 270), corners 10.
        assertArea(GlassArea(Rect(200f, 220f, 300f, 270f), List(4) { 10f }, 0.125f), moved)
    }

    @Test
    fun rowTurnsIntoAPillOnContact() {
        val bounds = Rect(0f, 0f, 300f, 60f)
        val radii = listOf(24f, 24f, 6f, 6f)
        assertEquals(radii, contactRowArea(bounds, radii, 0f).radii)
        assertEquals(List(4) { 30f }, contactRowArea(bounds, radii, 1f).radii)
        // Overshoot of the spring: still a pill, never more.
        assertEquals(List(4) { 30f }, contactRowArea(bounds, radii, 1.3f).radii)
    }

    @Test
    fun discIsCenteredAndTurnsIntoARoundedSquare() {
        val slot = Rect(0f, 0f, 160f, 160f)
        val rest = contactDiscArea(slot, 120f, 40f, 0f)
        assertEquals(Rect(20f, 20f, 140f, 140f), rest.rect)
        assertEquals(List(4) { 60f }, rest.radii)
        assertEquals(List(4) { 40f }, contactDiscArea(slot, 120f, 40f, 1f).radii)
    }

    @Test
    fun areasFollowEachElementArrivalAndHome() {
        val arrival = UnlockArrival(durationMs = 100, startScale = 0.5f, alphaMs = 100, staggerMs = 0, startDelayMs = 0, easing = LinearEasing, pivotY = 1f)
        val reveal = HomeReveal(durationMs = 100, startScale = 1f, alphaMs = 100, easing = LinearEasing, blur = 0.dp)
        val scene = GlassScene()
        val row = GlassSource(rank = 1) { GlassArea.of(it, List(4) { 8f }) }.at(Rect(0f, 100f, 200f, 200f))
        val disc = GlassSource(rank = 0) { GlassArea.of(it, List(4) { 20f }) }.at(Rect(80f, 300f, 120f, 340f))
        val unplaced = GlassSource(rank = 0) { GlassArea.of(it, List(4) { 0f }) }
        listOf(row, disc, unplaced).forEach { scene.sources[it] = Unit }
        scene.home = GlassHomeMotion(alpha = { 1f }, offsetY = { 0f }, arrival = { rank -> if (rank == 0) 1f else 0.5f })
        // Sources are not ordered: sorted from the top.
        val areas = homeGlassAreas(scene, arrival, reveal, 1f, null, Rect(0f, 0f, 200f, 400f), IntSize(200, 400)).sortedBy { it.rect.top }
        assertEquals(2, areas.size)
        // Row half-way: scale 0.75 around (100, 400), alpha 0.5.
        assertArea(GlassArea(Rect(25f, 175f, 175f, 250f), List(4) { 6f }, 0.5f), areas[0])
        // Disc in place.
        assertArea(GlassArea(Rect(80f, 300f, 120f, 340f), List(4) { 20f }, 1f), areas[1])
    }

    @Test
    fun noHomeMotionMeansNoGlass() {
        val scene = GlassScene()
        scene.sources[GlassSource(0) { GlassArea.of(it, List(4) { 0f }) }.at(Rect(0f, 0f, 10f, 10f))] = Unit
        val reveal = HomeReveal(100, 1f, 100, LinearEasing, 0.dp)
        val arrival = UnlockArrival(100, 1f, 100, 0, 0, LinearEasing, 1f)
        assertEquals(emptyList<GlassArea>(), homeGlassAreas(scene, arrival, reveal, 1f, null, Rect.Zero, IntSize.Zero))
    }

    @Test
    fun areaIsPlacedFromTheElementsOwnCoordinates() {
        // Contact pill of a 300 x 60 row, its corners from its own height.
        val source = GlassSource(0) { contactRowArea(it, listOf(24f, 24f, 6f, 6f), 1f) }
        assertNull(source.current())
        source.placement = GlassPlacement(Offset(40f, 500f), Size(300f, 60f))
        assertArea(GlassArea(Rect(40f, 500f, 340f, 560f), List(4) { 30f }, 1f), source.current()!!)
    }

    @Test
    fun scaledPlacementScalesTheCorners() {
        // Screen shrunk to 0.9 under a back gesture: the area and its corners follow.
        val placement = GlassPlacement(Offset(10f, 20f), Size(100f, 50f), scale = 0.9f)
        val area = GlassArea.of(Rect(0f, 0f, 100f, 50f), listOf(24f, 24f, 6f, 6f)).placed(placement)
        assertArea(GlassArea(Rect(10f, 20f, 100f, 65f), listOf(21.6f, 21.6f, 5.4f, 5.4f), 1f), area)
        assertEquals(Rect(10f, 20f, 100f, 65f), placement.bounds)
    }

    @Test
    fun viewportCutReducesTheCutCornersOnly() {
        val area = GlassArea.of(Rect(0f, 100f, 300f, 160f), listOf(24f, 24f, 6f, 6f))
        val viewport = Rect(0f, 0f, 300f, 1000f)
        assertSame(area, area.clippedTo(viewport))
        // Cut 2 px from the top: top corners reduced by the cut, bottom ones kept.
        assertArea(GlassArea(Rect(0f, 102f, 300f, 160f), listOf(22f, 22f, 6f, 6f), 1f), area.clippedTo(Rect(0f, 102f, 300f, 1000f))!!)
        // Cut past the corners: square on that side; the others at most half the remaining height.
        assertArea(GlassArea(Rect(0f, 100f, 300f, 130f), listOf(15f, 15f, 0f, 0f), 1f), area.clippedTo(Rect(0f, 0f, 300f, 130f))!!)
        // Outside, or only touching the edge: nothing.
        assertNull(area.clippedTo(Rect(0f, 200f, 300f, 400f)))
        assertNull(area.clippedTo(Rect(0f, 160f, 300f, 400f)))
    }

    @Test
    fun editorRowsHaveGlassWithoutHomeMotionAndAreCutByTheList() {
        // Favorites editor: first, middle and last rows of the group, the last half hidden below the list.
        val density = 2f
        fun radii(first: Boolean, last: Boolean) = Tokens.favoriteRadii(first, last).map { it.value * density }
        val scene = GlassScene()
        val rows = listOf(
            GlassSource(0) { GlassArea.of(it, radii(first = true, last = false)) }.at(Rect(16f, 100f, 1064f, 224f)),
            GlassSource(0) { GlassArea.of(it, radii(first = false, last = false)) }.at(Rect(16f, 228f, 1064f, 352f)),
            GlassSource(0) { GlassArea.of(it, radii(first = false, last = true)) }.at(Rect(16f, 356f, 1064f, 480f)),
        )
        rows.forEach { scene.sources[it] = Unit }
        scene.clip = Rect(0f, 0f, 1080f, 418f)
        val areas = glassAreas(scene).sortedBy { it.rect.top }
        assertEquals(3, areas.size)
        assertArea(GlassArea(Rect(16f, 100f, 1064f, 224f), listOf(48f, 48f, 12f, 12f), 1f), areas[0])
        assertArea(GlassArea(Rect(16f, 228f, 1064f, 352f), List(4) { 12f }, 1f), areas[1])
        // Cut 62 px from the bottom, past its 48 px corners: square there.
        assertArea(GlassArea(Rect(16f, 356f, 1064f, 418f), listOf(12f, 12f, 0f, 0f), 1f), areas[2])
    }

    @Test
    fun rowsOfABlockJoinIntoOneRegionWithTheCornersOfItsEnds() {
        // Favorites and "Search apps" with glass: square where rows meet, 4 px gaps (2 dp at density 2).
        val density = 2f
        fun radii(first: Boolean, last: Boolean) = Tokens.favoriteRadii(first, last, joined = true).map { it.value * density }
        val block = GlassGroup(join = 5f)
        val scene = GlassScene()
        val rows = listOf(
            GlassSource(2) { GlassArea.of(it, radii(first = true, last = false)) }.at(Rect(32f, 100f, 792f, 224f)),
            GlassSource(1) { GlassArea.of(it, radii(first = false, last = false)) }.at(Rect(32f, 228f, 792f, 352f)),
            GlassSource(0) { GlassArea.of(it, radii(first = false, last = true)) }.at(Rect(32f, 356f, 792f, 480f)),
        )
        rows.forEach { it.group = block; scene.sources[it] = Unit }
        // The pill keeps a region of its own.
        scene.sources[GlassSource(0) { GlassArea.of(it, List(4) { 32f }) }.at(Rect(350f, 600f, 480f, 664f))] = Unit
        val areas = glassAreas(scene).sortedBy { it.rect.top }
        assertEquals(2, areas.size)
        assertArea(GlassArea(Rect(32f, 100f, 792f, 480f), List(4) { 48f }, 1f), areas[0])
    }

    @Test
    fun aRowApartSplitsTheBlockAndArrivingRowsFadeItInWhole() {
        val square = List(4) { 0f }
        val top = GlassArea(Rect(0f, 0f, 100f, 60f), listOf(24f, 24f, 0f, 0f), 1f)
        val middle = GlassArea(Rect(0f, 62f, 100f, 122f), square, 1f)
        val bottom = GlassArea(Rect(0f, 124f, 100f, 184f), listOf(0f, 0f, 24f, 24f), 1f)
        // Middle row held: out of the group, the block splits above and below its slot.
        val apart = joinedAreas(listOf(top, bottom), join = 3f)
        assertEquals(listOf(top, bottom), apart)
        // Top row not yet arrived (transparent): the block is whole already, at the rows' mean opacity.
        val arriving = joinedAreas(listOf(top.copy(alpha = 0f), middle.copy(alpha = 0.5f), bottom), join = 3f)
        assertEquals(1, arriving.size)
        assertArea(GlassArea(Rect(0f, 0f, 100f, 184f), List(4) { 24f }, 0.5f), arriving[0])
    }

    @Test
    fun aScreenLeavingDoesNotClearTheNextScreensGlass() {
        val applied = mutableListOf<List<GlassArea>>()
        val regions = GlassRegions { applied += it }
        val home = Any()
        val editor = Any()
        val homeAreas = listOf(GlassArea.of(Rect(0f, 0f, 100f, 50f), List(4) { 10f }))
        val editorAreas = listOf(GlassArea.of(Rect(0f, 100f, 100f, 150f), List(4) { 10f }))
        regions.show(home, homeAreas)
        // Screen transition: both screens send nothing.
        regions.show(home, emptyList())
        regions.show(editor, emptyList())
        regions.show(editor, editorAreas)
        // Home is disposed after the editor has sent its areas, and an empty list from it changes nothing either.
        regions.release(home)
        regions.show(home, emptyList())
        assertEquals(listOf(homeAreas, emptyList(), editorAreas), applied)
        // Still screen: the same areas are not sent again.
        regions.show(editor, editorAreas)
        assertEquals(3, applied.size)
        // The editor leaves: its areas go.
        regions.release(editor)
        assertEquals(emptyList<GlassArea>(), applied.last())
    }

    @Test
    fun invisibleAreasAreNotSent() {
        val applied = mutableListOf<List<GlassArea>>()
        val regions = GlassRegions { applied += it }
        val sender = Any()
        regions.show(sender, listOf(GlassArea.of(Rect(0f, 0f, 100f, 50f), List(4) { 0f }, alpha = 0f), GlassArea.of(Rect(0f, 0f, 0f, 50f), List(4) { 0f })))
        assertEquals(emptyList<List<GlassArea>>(), applied)
    }

    @Test
    fun aSheetAddsItsAreaToTheScreensAndLeavesWithoutTouchingThem() {
        val applied = mutableListOf<List<GlassArea>>()
        val regions = GlassRegions { applied += it }
        val home = Any()
        val sheet = Any()
        val row = GlassArea.of(Rect(0f, 0f, 100f, 50f), List(4) { 0f })
        val under = GlassArea.of(Rect(0f, 200f, 100f, 400f), listOf(28f, 28f, 0f, 0f))
        regions.show(home, listOf(row))
        regions.sheet(sheet, under)
        assertEquals(listOf(row, under), applied.last())
        // The same area again sends nothing; the screen changing keeps the sheet's.
        regions.sheet(sheet, under)
        assertEquals(2, applied.size)
        regions.show(home, emptyList())
        assertEquals(listOf(under), applied.last())
        regions.show(home, listOf(row))
        // Another sheet leaving does not remove this one.
        regions.sheet(Any(), null)
        assertEquals(listOf(row, under), applied.last())
        regions.sheet(sheet, null)
        assertEquals(listOf(row), applied.last())
        regions.sheet(sheet, under)
        regions.clearSheet()
        assertEquals(listOf(row), applied.last())
    }

    @Test
    fun aSheetShrinksFromTheMiddleOfItsBottomEdge() {
        val corners = listOf(20f, 20f, 0f, 0f)
        assertArea(
            GlassArea(Rect(0f, 300f, 100f, 500f), listOf(20f, 20f, 0f, 0f), 1f),
            sheetArea(Offset(0f, 300f), Size(100f, 200f), null, corners),
        )
        assertArea(
            GlassArea(Rect(10f, 320f, 90f, 500f), listOf(16f, 16f, 0f, 0f), 1f),
            sheetArea(Offset(0f, 300f), Size(100f, 200f), ScaleFactor(0.8f, 0.9f), corners),
        )
    }
}
