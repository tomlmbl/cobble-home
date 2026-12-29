package io.github.tomlmbl.launcher.ui

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.view.RoundedRectBlurRegion
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/*
 * Frosted glass behind Home's elements (favorite rows, "Search apps" row, profile pill, dock discs), on Android 17
 * QPR2 (API 37.2) and later. The wallpaper is not drawn in Home's window, so an in-window blur cannot reach it.
 * Instead, an empty, translucent SurfaceView sits under the window's content and carries one blur region per element:
 * SurfaceFlinger blurs whatever is composited beneath that layer, the wallpaper included, in each rounded rectangle.
 * This relies on how SurfaceFlinger composes blur regions (everything beneath the layer), not on the documented
 * contract ("regions to be blurred on the SurfaceView's content"). Regions sharing a radius on one layer share a
 * single blur pass. SurfaceFlinger drops all blur of a layer past 10 blur regions, counted with those of the visible
 * layers above: the rows of a list join into one region ([GlassGroup]). Without support, or while the system turns
 * blur off, Home keeps its translucent surfaces.
 */

/** True on Android 17 QPR2 (API 37.2) and later, where a SurfaceView can carry blur regions. */
@get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.CINNAMON_BUN)
val glassSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2

/**
 * One blurred area in window pixels: a rounded rectangle, corner radii top-left, top-right, bottom-right,
 * bottom-left, its opacity, and its blur as a share of the surface's radius ([GlassSurface]). Each distinct share on
 * screen costs one more blur pass.
 */
data class GlassArea(val rect: Rect, val radii: List<Float>, val alpha: Float, val blur: Float = 1f) {
    /** Scaled by [scale] around [pivot], corners included. */
    fun scaled(scale: Float, pivot: Offset): GlassArea = if (scale == 1f) this else GlassArea(
        Rect(
            pivot.x + (rect.left - pivot.x) * scale, pivot.y + (rect.top - pivot.y) * scale,
            pivot.x + (rect.right - pivot.x) * scale, pivot.y + (rect.bottom - pivot.y) * scale,
        ),
        radii.map { it * scale },
        alpha,
    )

    fun translated(dy: Float): GlassArea = if (dy == 0f) this else copy(rect = rect.translate(0f, dy))

    fun faded(factor: Float): GlassArea = if (factor == 1f) this else copy(alpha = alpha * factor)

    /** Laid out in an element's own coordinates, where the element is in the window. */
    fun placed(at: GlassPlacement): GlassArea = GlassArea(
        Rect(at.origin + rect.topLeft * at.scale, at.origin + rect.bottomRight * at.scale),
        if (at.scale == 1f) radii else radii.map { it * at.scale },
        alpha,
    )

    /**
     * The part of this area inside [clip] (a scrolling list's viewport), null if none. A cut side has its corners
     * reduced by the depth of the cut, square once the cut reaches past them: the drawn surface is cut straight there.
     */
    fun clippedTo(clip: Rect): GlassArea? {
        val r = rect.intersect(clip)
        if (r.width <= 0f || r.height <= 0f) return null
        if (r == rect) return this
        val top = r.top - rect.top
        val bottom = rect.bottom - r.bottom
        val left = r.left - rect.left
        val right = rect.right - r.right
        val (tl, tr, br, bl) = radii
        return of(
            r,
            listOf(tl - maxOf(top, left), tr - maxOf(top, right), br - maxOf(bottom, right), bl - maxOf(bottom, left)),
            alpha,
        )
    }

    companion object {
        /** Rounded rectangle [rect] with corners [radii], each at most half the shorter side. */
        fun of(rect: Rect, radii: List<Float>, alpha: Float = 1f): GlassArea {
            val max = rect.minDimension / 2f
            return GlassArea(rect, radii.map { it.coerceIn(0f, max) }, alpha)
        }
    }
}

/**
 * Home's draw-time transforms at one frame, from the element outward: its unlock arrival (scale around a common
 * point, opacity), Home's vertical offset and opacity (catalog axis, fade), then Home's reveal (scale, opacity).
 * They are drawn without changing the layout, so the layout bounds of an element do not include them.
 */
data class GlassMotion(
    val arrivalScale: Float = 1f,
    val arrivalAlpha: Float = 1f,
    val arrivalPivot: Offset = Offset.Zero,
    val offsetY: Float = 0f,
    val homeAlpha: Float = 1f,
    val revealScale: Float = 1f,
    val revealPivot: Offset = Offset.Zero,
    val revealAlpha: Float = 1f,
)

/** [area], laid out without Home's draw-time transforms, where and how it is drawn at this frame. */
fun GlassArea.moved(motion: GlassMotion): GlassArea = scaled(motion.arrivalScale, motion.arrivalPivot)
    .translated(motion.offsetY)
    .scaled(motion.revealScale, motion.revealPivot)
    .faded(motion.arrivalAlpha * motion.homeAlpha * motion.revealAlpha)

/**
 * Favorite row whose surface goes from its corners [radii] toward a pill with the contact [progress] (as drawn by
 * [contactSurface]), in [bounds].
 */
fun contactRowArea(bounds: Rect, radii: List<Float>, progress: Float): GlassArea {
    val pill = bounds.height / 2f
    val p = progress.coerceIn(0f, 1.2f)
    return GlassArea.of(bounds, radii.map { it + (pill - it) * p })
}

/**
 * Dock disc of [diameter] centered in the slot [bounds], becoming a rounded square of [squareRadius] with the contact
 * [progress] (as drawn by [contactDisc]).
 */
fun contactDiscArea(bounds: Rect, diameter: Float, squareRadius: Float, progress: Float): GlassArea {
    val disc = Rect(Offset(bounds.center.x - diameter / 2f, bounds.center.y - diameter / 2f), androidx.compose.ui.geometry.Size(diameter, diameter))
    val r = lerp(diameter / 2f, squareRadius, progress.coerceIn(0f, 1f))
    return GlassArea.of(disc, List(4) { r })
}

/**
 * Where an element is in the window: its top-left corner, its layout size and its scale there. Layers of the element
 * and of its ancestors are included (a dragged row, the screen shrinking under a back gesture); draw-time transforms
 * are not (Home's arrival, reveal and offset, followed through [GlassMotion]).
 */
data class GlassPlacement(val origin: Offset, val size: Size, val scale: Float = 1f) {
    /** Layout box in the window, unclipped. */
    val bounds: Rect get() = Rect(origin, size * scale)

    companion object {
        /** Placement of [coordinates], read from the corners of its layout box. */
        fun of(coordinates: LayoutCoordinates): GlassPlacement {
            val size = coordinates.size.toSize()
            val origin = coordinates.localToWindow(Offset.Zero)
            val scale = if (size.width > 0f) (coordinates.localToWindow(Offset(size.width, 0f)).x - origin.x) / size.width else 1f
            return GlassPlacement(origin, size, scale)
        }
    }
}

/**
 * Elements whose areas join into one region where they touch or nearly touch, vertically: the rows of a list. Areas
 * closer than [join] (window pixels) become one area, from the top of the first to the bottom of the last, with the
 * top corners of the first and the bottom corners of the last; a row apart (held, or with a row missing in between)
 * keeps its own region.
 */
class GlassGroup(val join: Float)

/**
 * [areas] of one [GlassGroup] joined into vertical runs. Opacity of a run: the mean of its areas, invisible ones
 * included, so while the rows arrive one after another the block fades in whole rather than growing row by row.
 */
fun joinedAreas(areas: List<GlassArea>, join: Float): List<GlassArea> {
    val runs = mutableListOf<MutableList<GlassArea>>()
    var bottom = 0f
    for (a in areas.filter { it.rect.height > 0f }.sortedBy { it.rect.top }) {
        if (runs.isEmpty() || a.rect.top - bottom > join) {
            runs += mutableListOf(a)
            bottom = a.rect.bottom
        } else {
            runs.last() += a
            bottom = maxOf(bottom, a.rect.bottom)
        }
    }
    return runs.map { run ->
        val first = run.first()
        val last = run.maxBy { it.rect.bottom }
        GlassArea(
            Rect(run.minOf { it.rect.left }, first.rect.top, run.maxOf { it.rect.right }, last.rect.bottom),
            listOf(first.radii[0], first.radii[1], last.radii[2], last.radii[3]),
            run.map { it.alpha }.average().toFloat(),
        )
    }
}

/** Areas of [sources] (computed by [area]), those of a [GlassGroup] joined; elements without a group stay alone. */
fun groupedAreas(sources: Collection<GlassSource>, area: (GlassSource) -> GlassArea?): List<GlassArea> {
    val alone = mutableListOf<GlassArea>()
    val groups = LinkedHashMap<GlassGroup, MutableList<GlassArea>>()
    for (source in sources) {
        val a = area(source) ?: continue
        val group = source.group
        if (group == null) alone += a else groups.getOrPut(group) { mutableListOf() } += a
    }
    return alone + groups.flatMap { (group, areas) -> joinedAreas(areas, group.join) }
}

/** An element with glass: where it is, its area in its own coordinates at the current frame, its rank. */
class GlassSource(rank: Int, area: (Rect) -> GlassArea?) {
    /** Unlock arrival rank, from the bottom (0) upward. */
    var rank by mutableIntStateOf(rank)
    /**
     * Group whose areas join into one region; null: a region of its own. Observed: a row leaving or joining the block
     * (held, then dropped) sends the regions again.
     */
    var group by mutableStateOf<GlassGroup?>(null)
    /** Area from the element's layout box, in its own coordinates; read at each frame. */
    var area: (Rect) -> GlassArea? = area
    /** Set at each placement, before the frame is drawn; null until placed. */
    var placement: GlassPlacement? = null

    /** Area in the window at the current frame; null until placed or without glass. */
    fun current(): GlassArea? = placement?.let { at -> area(Rect(Offset.Zero, at.size))?.placed(at) }
}

/** Home's transforms the glass follows; read at each frame. */
class GlassHomeMotion(
    val alpha: () -> Float,
    val offsetY: () -> Float,
    /** Arrival progress of [rank] (0 hidden, 1 in place). */
    val arrival: (rank: Int) -> Float,
)

/** Elements with glass on one screen (Home, the favorites editor), and Home's transforms. */
class GlassScene {
    val sources = mutableStateMapOf<GlassSource, Unit>()
    var home by mutableStateOf<GlassHomeMotion?>(null)
    /** Viewport of the screen's scrolling list in the window, which cuts its rows; null: no cut. */
    var clip: Rect? = null
    /**
     * Called when an element moves in layout (scroll, list animations, layers): sends the areas within the same frame.
     * Placement is known only after layout, after state changes are dispatched for this frame: through state, the
     * areas would follow one frame late.
     */
    var moved: () -> Unit = {}
}

/**
 * Areas of [scene] at the current frame, without Home's draw-time transforms, cut by its list's viewport, grouped
 * rows joined.
 */
fun glassAreas(scene: GlassScene): List<GlassArea> {
    val clip = scene.clip
    return groupedAreas(scene.sources.keys) { source ->
        val area = source.current() ?: return@groupedAreas null
        if (clip == null) area else area.clippedTo(clip)
    }
}

/**
 * Groove in the [gap] above this row of a glass block, the row's width: the rows of one blur region stay apart. Drawn
 * with the row, so it follows the row's layers and fades.
 */
fun Modifier.groove(gap: Dp = Tokens.favoritesGroupGap, color: () -> Color): Modifier = drawBehind {
    val h = gap.toPx()
    drawRect(color(), topLeft = Offset(0f, -h), size = Size(size.width, h))
}

/** Glass scene of the current screen; null when glass is not shown (unsupported, blur turned off). */
val LocalGlass = compositionLocalOf<GlassScene?> { null }

/** Opacity of the enclosing group (hidden dock, sliding dock slot), applied to its elements' glass. */
val LocalGlassAlpha = compositionLocalOf<() -> Float> { { 1f } }

/**
 * Registers this element's glass while glass is shown: [area] maps its layout bounds (window pixels) to the area at
 * the current frame, read at each frame (it may read state, such as the contact progress). [group]: joined with the
 * other elements of the group where they touch.
 */
@Composable
fun Modifier.glass(rank: Int, group: GlassGroup? = null, area: (Rect) -> GlassArea?): Modifier {
    val scene = LocalGlass.current ?: return this
    val groupAlpha = LocalGlassAlpha.current
    val source = remember { GlassSource(rank, area) }
    source.rank = rank
    source.group = group
    source.area = { bounds -> area(bounds)?.faded(groupAlpha()) }
    DisposableEffect(scene, source) {
        scene.sources[source] = Unit
        onDispose { scene.sources.remove(source) }
    }
    return onGloballyPositioned { source.placement = GlassPlacement.of(it); scene.moved() }
}

/**
 * Areas shown on the single glass surface, which successive screens send to (Home, the favorites editor; both are
 * composed during a screen transition, and the leaving one is disposed after the new one has sent its areas). The last
 * screen to send areas owns them: another screen's empty list or disposal leaves them. A sheet over the screen has
 * its own area, added after the screen's ([sheet]). Only changes reach [apply], so a still screen sets nothing.
 */
class GlassRegions(private val apply: (List<GlassArea>) -> Unit) {
    private var owner: Any? = null
    private var screen: List<GlassArea> = emptyList()
    private var sheetOwner: Any? = null
    private var sheet: GlassArea? = null
    private var shown: List<GlassArea> = emptyList()

    fun show(sender: Any, areas: List<GlassArea>) {
        val visible = areas.filter { it.visible }
        if (visible.isEmpty() && sender !== owner) return
        owner = if (visible.isEmpty()) null else sender
        screen = visible
        send()
    }

    /** Blurs the wallpaper under a sheet, in its shape [area]; null: no sheet. Same ownership rule as [show]. */
    fun sheet(sender: Any, area: GlassArea?) {
        val visible = area?.takeIf { it.visible }
        if (visible == null && sender !== sheetOwner) return
        sheetOwner = if (visible == null) null else sender
        sheet = visible
        send()
    }

    /** Removes the sheet's area, whoever sent it: Home stops and closes its sheets without drawing. */
    fun clearSheet() {
        sheetOwner = null
        sheet = null
        send()
    }

    private val GlassArea.visible get() = alpha > 0.004f && blur > 0.01f && rect.width > 0f && rect.height > 0f

    private fun send() {
        val all = screen + listOfNotNull(sheet)
        if (all == shown) return
        shown = all
        apply(all)
    }

    /** [sender] leaves: its areas, if still shown, are removed. */
    fun release(sender: Any) = show(sender, emptyList())

    /** Sends the shown areas again (the surface was created again). */
    fun reapply() = apply(shown)
}

/**
 * Empty, translucent SurfaceView under Home's window content, carrying the blur regions. Only used where
 * [glassSupported] is true.
 */
class GlassSurface(context: Context, private val radiusPx: Float) {
    val view: SurfaceView = SurfaceView(context).apply {
        holder.setFormat(PixelFormat.TRANSLUCENT)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        isFocusable = false
        // The surface is destroyed when Home stops and created again when it starts: send the regions again then.
        holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {}
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                regions.reapply()
            }
            override fun surfaceDestroyed(holder: SurfaceHolder) {}
        })
    }
    private val origin = IntArray(2)
    val regions: GlassRegions = GlassRegions { shown ->
        if (!glassSupported) return@GlassRegions
        view.getLocationInWindow(origin)
        view.setBlurRegions(shown.map { a ->
            val (tl, tr, br, bl) = a.radii
            RoundedRectBlurRegion(
                RectF(a.rect.left - origin[0], a.rect.top - origin[1], a.rect.right - origin[0], a.rect.bottom - origin[1]),
                // Order expected by the platform: top-left, top-right, bottom-left, bottom-right, x then y.
                floatArrayOf(tl, tl, tr, tr, bl, bl, br, br),
                a.alpha.coerceIn(0f, 1f),
                radiusPx * a.blur,
            )
        })
    }
}

/**
 * Frosted glass under a floating menu, in its own window: fills the parent, which the window wraps, and blurs what is
 * below that window (Home and the wallpaper) in the menu's shape. [area] maps the parent's bounds to the menu at the
 * current frame.
 */
@Composable
fun BoxScope.MenuGlass(area: (Rect) -> GlassArea) {
    val context = LocalContext.current
    val radius = with(LocalDensity.current) { Tokens.glassBlur.toPx() }
    val surface = remember(context, radius) { GlassSurface(context, radius) }
    AndroidView({ surface.view }, Modifier.matchParentSize())
    Spacer(Modifier.matchParentSize().graphicsLayer().drawBehind { surface.regions.show(surface, listOf(area(Rect(Offset.Zero, size)))) })
}

/**
 * Sends a screen's glass [areas] to [surface]: at each frame where one of their inputs changes (drawn on its own
 * layer, in the same frame as the screen), and when an element of [scene] moves in layout. [areas] returns an empty
 * list while no glass is shown.
 */
@Composable
fun GlassSender(surface: GlassSurface, scene: GlassScene?, areas: () -> List<GlassArea>) {
    val sender = remember { Any() }
    val current by rememberUpdatedState(areas)
    DisposableEffect(surface, scene) {
        scene?.moved = { surface.regions.show(sender, current()) }
        onDispose {
            scene?.moved = {}
            surface.regions.release(sender)
        }
    }
    Spacer(Modifier.fillMaxSize().graphicsLayer().drawBehind { surface.regions.show(sender, current()) })
}
