package io.github.tomlmbl.launcher.home

import android.graphics.Rect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import io.github.tomlmbl.launcher.ui.GlassArea
import io.github.tomlmbl.launcher.ui.contactDiscArea
import io.github.tomlmbl.launcher.ui.glass
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import io.github.tomlmbl.launcher.ui.LocalSheetMotion
import io.github.tomlmbl.launcher.ui.ScreenTransitions
import io.github.tomlmbl.launcher.ui.LocalOpening
import io.github.tomlmbl.launcher.ui.contactProgress
import io.github.tomlmbl.launcher.ui.deferredPress
import io.github.tomlmbl.launcher.ui.pressScale
import io.github.tomlmbl.launcher.ui.pressedIn
import io.github.tomlmbl.launcher.R
import io.github.tomlmbl.launcher.apps.App
import io.github.tomlmbl.launcher.context.Dock
import io.github.tomlmbl.launcher.context.Profile
import io.github.tomlmbl.launcher.ui.Sheet
import io.github.tomlmbl.launcher.ui.SheetRadio
import io.github.tomlmbl.launcher.ui.SheetRow
import io.github.tomlmbl.launcher.ui.SheetSurface
import io.github.tomlmbl.launcher.ui.SheetTitle
import io.github.tomlmbl.launcher.ui.Tokens
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt

@Composable
fun profileLabel(profile: Profile): String = stringResource(
    when (profile) {
        Profile.WORK -> R.string.profile_work
        Profile.HOME -> R.string.profile_home
        Profile.OUT -> R.string.profile_out
        Profile.WORKOUT -> R.string.profile_workout
        Profile.TRAVEL -> R.string.profile_travel
    }
)

/** Themed icon loader: app, size in pixels, colors of the glyph, the disc and its outline. */
typealias ThemedIcons = suspend (App, Int, Int, Int, Int) -> ImageBitmap

/** Themed icon of [app] in the current theme colors, reloaded when they change; null while loading. */
@Composable
fun themedIcon(
    app: App?,
    icon: ThemedIcons,
    size: Dp = Tokens.dockIconSize,
    disc: Color = Tokens.dockIconVeil,
): ImageBitmap? {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val glyph = Tokens.themedIcon.toArgb()
    val veil = disc.toArgb()
    val outline = Tokens.dockIconOutline.toArgb()
    // Keyed on the app, not its identity: an app update (new icon) reloads it.
    return produceState<ImageBitmap?>(null, app, px, glyph, veil, outline) { value = app?.let { icon(it, px, glyph, veil, outline) } }.value
}

/** Content of an empty slot in the dock slot picker's preview. */
private object EmptySlot

/** Empty dock slot: thin circle and "+" (`Dock slot`, Empty state). */
@Composable
private fun EmptySlotIcon() {
    Box(
        Modifier.size(Tokens.dockIconSize).border(Tokens.emptySlotBorder, Tokens.onWallpaperMuted, CircleShape),
        contentAlignment = Alignment.Center,
    ) { BasicText("+", style = Tokens.favorite.copy(shadow = null), modifier = Modifier.clearAndSetSemantics {}) }
}

/** Dock being chosen during onboarding: selected apps in their slots, "+" elsewhere; decorative. */
@Composable
fun DockChoicePreview(apps: List<App>, icon: ThemedIcons, modifier: Modifier = Modifier) {
    Row(modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(Tokens.dockSpacing)) {
        repeat(Dock.SIZE) { index ->
            val app = apps.getOrNull(index)
            val image = themedIcon(app, icon)
            Box(Modifier.size(Tokens.dockSlotSize), contentAlignment = Alignment.Center) {
                when {
                    image != null -> Image(image, contentDescription = null, modifier = Modifier.size(Tokens.dockIconSize))
                    app == null -> EmptySlotIcon()
                }
            }
        }
    }
}

/**
 * Dock of the profile shown by [switch]: three fixed slots, themed icons. An empty slot, or one whose app is gone, shows
 * "+". Tapping "+" or long-pressing a slot opens the picker. [profiles]: the chosen ones, whose icons are loaded ahead
 * so that none is missing during a switch.
 */
@Composable
fun DockRow(
    switch: DockSwitch,
    profiles: List<Profile>,
    dock: (Profile) -> Dock,
    installed: Map<String, App>,
    icon: ThemedIcons,
    onLaunch: (App, Rect?) -> Unit,
    onSlot: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = { profile: Profile, index: Int -> dock(profile).slots[index]?.let { installed[it.appId] } }
    val veil = Tokens.homeSurfaceStrong
    val glyphs = HashMap<String, ImageBitmap?>()
    for (profile in (profiles + switch.shown).distinct()) repeat(Dock.SIZE) { index ->
        app(profile, index)?.takeIf { it.id !in glyphs }?.let { a -> key(a.id) { glyphs[a.id] = themedIcon(a, icon, disc = Color.Transparent) } }
    }
    SideEffect { switch.appAt = { profile, index -> app(profile, index)?.id } }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Tokens.dockSpacing)) {
        repeat(Dock.SIZE) { index ->
            DockSlot(switch, index, { app(it, index) }, { glyphs[it.id] }, veil, icon, onLaunch, onSlot = { onSlot(index) })
        }
    }
}

/**
 * One slot. Its disc (frosted glass where shown) and what it shows are drawn from one geometry, [area], which the glass
 * follows too: a single disc, hence a single blur region, whatever the switch.
 */
@Composable
private fun DockSlot(
    switch: DockSwitch,
    index: Int,
    appOf: (Profile) -> App?,
    glyph: (App) -> ImageBitmap?,
    veil: Color,
    icon: ThemedIcons,
    onLaunch: (App, Rect?) -> Unit,
    onSlot: () -> Unit,
) {
    val app = appOf(switch.shown)
    val slot = switch.slots[index]
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val interaction = remember { MutableInteractionSource() }
    val press = deferredPress(interaction)
    // Bounds this slot last launched from: they can move while the app opens.
    var launched by remember { mutableStateOf<Rect?>(null) }
    val contact = contactProgress(press, held = launched != null && LocalOpening.current.value == launched)
    val density = LocalDensity.current
    val discPx = with(density) { Tokens.dockIconSize.toPx() }
    val squarePx = with(density) { Tokens.contactDockRadius.toPx() }
    val ring = Tokens.onWallpaperMuted
    val plus = rememberTextMeasurer().measure("+", Tokens.favorite.copy(shadow = null))
    val targets = LocalReturnTargets.current

    // The two contents and how far the second one has come in; the same app in both profiles counts as one.
    fun swiped() = switch.swipe?.takeIf { appOf(it.from)?.id != appOf(it.to)?.id }
    fun discAlpha(): Float {
        val swipe = switch.swipe
        val old = slot.leaving
        return when {
            swipe != null -> discShare(appOf(swipe.from) != null, appOf(swipe.to) != null, switch.roll(index))
            old != null -> discShare(appOf(old.profile) != null, appOf(slot.current.profile) != null, slot.current.alpha.value)
            else -> if (appOf(slot.current.profile) != null) 1f else 0f
        }
    }
    fun area(size: ComposeRect): GlassArea {
        val tight = if (switch.swipe == null) slot.squeeze.value else 0f
        val touched = if (app != null) contact.value else 0f
        val scale = 1f - Tokens.dockSwitchSqueeze * tight
        val disc = contactDiscArea(size, discPx * scale, squarePx * scale, maxOf(touched, tight))
        val shift = if (swiped() != null) switch.shove(index) * density.density else 0f
        return disc.copy(rect = disc.rect.translate(shift, 0f), alpha = discAlpha())
    }

    val label = if (app == null) stringResource(R.string.add_to_dock_slot, profileLabel(switch.shown), index + 1) else app.label
    val replace = stringResource(R.string.replace)
    val paused = stringResource(R.string.paused)
    Box(
        Modifier
            .size(Tokens.dockSlotSize)
            .glass(rank = 0) { area(it) }
            .onGloballyPositioned { bounds = it.windowRect() }
            // Long press consumed here: it must not open the Home menu.
            .combinedClickable(
                interaction, indication = null,
                onClickLabel = if (app == null) label else null,
                onLongClickLabel = if (app == null) null else replace,
                onLongClick = onSlot,
            ) { if (app == null) onSlot() else { launched = bounds; onLaunch(app, bounds) } }
            .semantics {
                contentDescription = label
                if (app?.paused == true) stateDescription = paused
                if (app != null) customActions = listOf(CustomAccessibilityAction(replace) { onSlot(); true })
            },
    ) {
        // The app's return target: its full icon, disc included. Keyed on the app, whose place it registers.
        if (app != null) key(app.id) {
            themedIcon(app, icon, disc = veil)?.let { Spacer(Modifier.matchParentSize().returnTarget(app.id, ReturnLook.Icon(it))) }
        } else Box(Modifier.matchParentSize().pressedIn(press, CircleShape))
        Spacer(
            Modifier
                .matchParentSize()
                // Replaced by the return surface during a gesture return.
                .graphicsLayer { alpha = if (app != null && targets?.hidden == app.id) 0f else 1f }
                .then(if (app == null) Modifier.pressScale(interaction, Offset(0.5f, 0.5f)) else Modifier)
                .drawBehind {
                    val at = area(ComposeRect(Offset.Zero, size))
                    val corner = CornerRadius(at.radii[0])
                    val dim = if (app?.paused == true) Tokens.disabledAlpha else 1f
                    val touched = if (app != null) contact.value.coerceIn(0f, 1f) else 0f
                    // Veil doubled on touch: a second coat over the first.
                    val coat = 1f - (1f - veil.alpha) * (1f - veil.alpha * touched)
                    if (at.alpha > 0f) drawRoundRect(veil.copy(alpha = coat * at.alpha * dim), at.rect.topLeft, at.rect.size, corner)
                    if (at.alpha < 1f) {
                        val w = Tokens.emptySlotBorder.toPx()
                        drawRoundRect(ring, at.rect.topLeft + Offset(w / 2, w / 2), Size(at.rect.width - w, at.rect.height - w), CornerRadius((at.radii[0] - w / 2).coerceAtLeast(0f)), Stroke(w), (1f - at.alpha) * ring.alpha)
                    }
                    fun face(profile: Profile, alpha: Float, scale: Float, offset: Offset, degrees: Float) {
                        if (alpha <= 0f) return
                        val shown = appOf(profile)
                        withTransform({
                            translate(offset.x, offset.y)
                            rotate(degrees, center)
                            scale(scale, scale, center)
                        }) {
                            if (shown == null) drawText(plus, topLeft = Offset(center.x - plus.size.width / 2f, center.y - plus.size.height / 2f), alpha = alpha.coerceIn(0f, 1f))
                            else glyph(shown)?.let { image ->
                                drawImage(image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = alpha.coerceIn(0f, 1f) * if (shown.paused) Tokens.disabledAlpha else 1f)
                            }
                        }
                    }
                    val swipe = switch.swipe
                    if (swipe == null) {
                        slot.leaving?.let { face(it.profile, it.alpha.value, it.scale.value, Offset.Zero, 0f) }
                        slot.current.let { face(it.profile, it.alpha.value, it.scale.value, Offset.Zero, 0f) }
                    } else if (swiped() == null) face(swipe.from, 1f, 1f, Offset.Zero, 0f)
                    else {
                        val roll = switch.roll(index)
                        val shift = Offset(switch.shove(index) * density.density, 0f)
                        clipPath(Path().apply { addRoundRect(RoundRect(at.rect, corner)) }) {
                            for ((profile, turn) in listOf(swipe.from to roll, swipe.to to roll - 1f)) {
                                val degrees = Tokens.dockRollDegrees * turn * swipe.direction
                                face(profile, 1f, 1f, shift + ProfileSwipe.onCircle(degrees) * density.density, degrees)
                            }
                        }
                    }
                },
        )
    }
}

/**
 * Discreet active profile indicator: pill and profile name, which carries the information, drawn in Home like the
 * rest (no blurred window). 48 dp touch target extended upward only, up to the dock slots. Tap: profile sheet. Swipe:
 * next profile to the left, previous one to the right, the dock following the finger.
 */
@Composable
fun ProfileIndicator(switch: DockSwitch, profiles: List<Profile>, onClick: () -> Unit, onChoose: (Profile) -> Unit) {
    val description = stringResource(R.string.profile_indicator, profileLabel(switch.shown))
    val nextLabel = stringResource(R.string.next_profile)
    val previousLabel = stringResource(R.string.previous_profile)
    val interaction = remember { MutableInteractionSource() }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = Tokens.indicatorLabel
    val names = (profiles + switch.shown).distinct().associateWith { measurer.measure(profileLabel(it), style, softWrap = false, maxLines = 1) }
    val inset = with(density) { Tokens.Space.l.toPx() }
    fun widthOf(profile: Profile) = (names[profile]?.size?.width ?: 0) + 2 * inset
    // Drawn width: from one name to the other, at draw time. The layout takes the final width at once, centered.
    fun drawnWidth(): Float {
        val swipe = switch.swipe
        return if (swipe != null) lerp(widthOf(swipe.from), widthOf(swipe.to), switch.pillRoll())
        else switch.pill.let { p -> widthOf(p.current.profile).let { to -> if (p.width.value == 1f) to else lerp(p.widthFrom, to, p.width.value) } }
    }
    SideEffect { switch.pillWidth = ::drawnWidth }
    fun area(size: ComposeRect): GlassArea {
        val scale = 1f - Tokens.pillSwitchSqueeze * if (switch.swipe == null) switch.pill.squeeze.value else 0f
        val center = size.center + Offset(switch.pillShove() * density.density, 0f)
        val w = drawnWidth() * scale
        val h = size.height * scale
        return GlassArea.of(ComposeRect(center.x - w / 2, center.y - h / 2, center.x + w / 2, center.y + h / 2), List(4) { h / 2 })
    }
    val base = Tokens.homeSurfaceBase
    val chosen by rememberUpdatedState(profiles)
    Box(
        Modifier
            .heightIn(min = Tokens.touchTarget)
            .widthIn(min = Tokens.touchTarget)
            .draggable(
                rememberDraggableState { switch.drag(it / density.density, chosen) }, Orientation.Horizontal,
                onDragStopped = { velocity -> switch.release(velocity / density.density)?.let(onChoose) },
            )
            .combinedClickable(interaction, indication = null, role = Role.Button, onLongClick = onClick, onClick = onClick)
            .semantics {
                contentDescription = description
                customActions = listOf(-1 to nextLabel, 1 to previousLabel).map { (direction, label) ->
                    CustomAccessibilityAction(label) { onChoose(ProfileSwipe.target(chosen, switch.shown, direction)); true }
                }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier
                .pressScale(interaction, Offset(0.5f, 0.5f))
                .size(with(density) { widthOf(switch.shown).toDp() }, maxOf(Tokens.indicatorHeight, with(density) { (names[switch.shown]?.size?.height ?: 0).toDp() }))
                .glass(rank = 0) { area(it) }
                .drawBehind {
                    val at = area(ComposeRect(Offset.Zero, size))
                    val corner = CornerRadius(at.radii[0])
                    drawRoundRect(base, at.rect.topLeft, at.rect.size, corner)
                    fun name(profile: Profile, alpha: Float, shift: Float) {
                        val text = names[profile] ?: return
                        if (alpha <= 0f) return
                        scale(at.rect.height / size.height, at.rect.center) {
                            drawText(text, topLeft = at.rect.center + Offset(shift - text.size.width / 2f, -text.size.height / 2f), alpha = alpha.coerceIn(0f, 1f))
                        }
                    }
                    val swipe = switch.swipe
                    if (swipe == null) {
                        switch.pill.leaving?.let { name(it.profile, it.alpha.value, 0f) }
                        switch.pill.current.let { name(it.profile, it.alpha.value, 0f) }
                    } else clipPath(Path().apply { addRoundRect(RoundRect(at.rect, corner)) }) {
                        val roll = switch.pillRoll()
                        val slide = Tokens.pillRollSlide.toPx() * swipe.direction
                        name(swipe.from, 1f - 2f * roll, slide * roll)
                        name(swipe.to, 2f * roll - 1f, slide * (roll - 1f))
                    }
                },
        ) {
            // Ripple inside the pill; touch target unchanged.
            Box(Modifier.matchParentSize().pressedIn(deferredPress(interaction), Tokens.pillShape))
        }
    }
}

/** Non-interactive indicator, above the dock slot picker sheet (`Dock`, Pressed state). */
@Composable
private fun IndicatorPreview(profile: Profile, modifier: Modifier = Modifier) {
    Box(modifier.heightIn(min = Tokens.touchTarget), contentAlignment = Alignment.BottomCenter) {
        IndicatorPill(profileLabel(profile))
    }
}

/** Pill at Home's base surface level (frosted glass where shown), without outline, and profile name. */
@Composable
private fun IndicatorPill(name: String) {
    Box(
        Modifier
            .glass(rank = 0) { bounds -> GlassArea.of(bounds, List(4) { bounds.height / 2f }) }
            .background(Tokens.homeSurfaceBase, Tokens.pillShape)
            .heightIn(min = Tokens.indicatorHeight)
            .padding(horizontal = Tokens.Space.l),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(name, style = Tokens.indicatorLabel, maxLines = 1, softWrap = false)
    }
}

/**
 * Profile sheet: the three chosen profiles, the active one checked, each with its dock's three icons, without added
 * color; a tap applies at once.
 */
@Composable
fun ProfileSheet(
    selected: List<Profile>,
    active: Profile?,
    dock: (Profile) -> Dock,
    installed: Map<String, App>,
    icon: ThemedIcons,
    onChoose: (Profile) -> Unit,
    onDismiss: () -> Unit,
) {
    Sheet(onDismiss) {
        SheetTitle(stringResource(R.string.profile))
        selected.forEach { profile ->
            SheetRow(onClick = { onChoose(profile) }, role = Role.RadioButton, modifier = Modifier.semantics { this.selected = profile == active }) {
                SheetRadio(profile == active)
                BasicText(profileLabel(profile), style = Tokens.menuLabel, modifier = Modifier.weight(1f))
                DockPreview(dock(profile), installed, icon)
            }
        }
    }
}

/** A dock's three slots, small; decorative. */
@Composable
private fun DockPreview(dock: Dock, installed: Map<String, App>, icon: ThemedIcons) {
    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(Tokens.dockPreviewSpacing)) {
        dock.slots.forEach { slot ->
            val image = themedIcon(slot?.let { installed[it.appId] }, icon, Tokens.dockPreviewIcon)
            Box(Modifier.size(Tokens.dockPreviewIcon), contentAlignment = Alignment.Center) {
                if (image != null) Image(image, contentDescription = null, modifier = Modifier.size(Tokens.dockPreviewIcon))
                else Box(Modifier.size(Tokens.dockPreviewIcon).border(Tokens.hairline, Tokens.onSheetMuted, CircleShape))
            }
        }
    }
}

/**
 * Position of Home's dock, vertical center of its icons in the window: the slot picker's preview leaves from and
 * returns to it with the sheet. [lifted]: the preview is composed (exit included); Home's dock is then hidden,
 * otherwise both would overlap while Home comes back.
 */
class DockAnchor {
    var centerY by mutableFloatStateOf(Float.NaN)
    var lifted by mutableStateOf(false)
}

/** Records the element's vertical center in [anchor]. */
fun Modifier.dockAnchor(anchor: DockAnchor): Modifier = onGloballyPositioned { anchor.centerY = it.boundsInWindow().center.y }

/**
 * Replacing a slot: the rest of Home fades out; the profile's dock and its indicator sit just above the sheet, the
 * target slot ringed with the accent. The sheet holds the picker. Tapping a slot in the preview targets it, sheet
 * open ([onSlot]); a tap above, outside the dock row, cancels.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DockSlotSheet(
    profile: Profile,
    dock: Dock,
    index: Int,
    installed: Map<String, App>,
    icon: ThemedIcons,
    anchor: DockAnchor,
    onSlot: (Int) -> Unit,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Sheet progress (0 off screen, 1 in place): the dock slides from its place on Home to above the sheet, and the
    // target slot takes its outline, in step with the sheet (opening, drag, closing).
    val motion = LocalSheetMotion.current
    val progress = { motion?.let { if (it.height > 0f) 1f - it.shown / it.height else 0f } ?: 1f }
    var ownCenter by remember { mutableFloatStateOf(Float.NaN) }
    // Icons loaded before hiding Home's dock: otherwise one frame without icons on opening.
    val apps = dock.slots.map { slot -> slot?.let { installed[it.appId] } }
    val images = apps.map { themedIcon(it, icon) }
    val ready = apps.indices.all { apps[it] == null || images[it] != null }
    // Once lifted, Home's dock stays hidden until the end: a chosen app whose icon is still loading does not make it
    // reappear under the descending preview.
    SideEffect { if (ready) anchor.lifted = true }
    DisposableEffect(anchor) { onDispose { anchor.lifted = false } }
    val accent = Tokens.accent
    // Keyboard opening: the dock preview gives way to the results in step with the keyboard, the sheet rising with it;
    // it comes back the same way on closing. 0 without keyboard, 1 keyboard open.
    val density = LocalDensity.current
    val imeNow = WindowInsets.ime.getBottom(density)
    val imeFull = maxOf(WindowInsets.imeAnimationSource.getBottom(density), WindowInsets.imeAnimationTarget.getBottom(density))
    val typing = if (imeFull > 0) (imeNow.toFloat() / imeFull).coerceIn(0f, 1f) else 0f
    Column(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .imePadding(),
    ) {
        if (typing < 1f) Column(
            Modifier
                .weight(1f - typing)
                .fillMaxWidth()
                // Faded out in the first half of the collapse, while its room still fits its content: no clipping,
                // which would also hide it on its way from Home's dock.
                .graphicsLayer { alpha = (1f - 2 * typing).coerceAtLeast(0f) }
                // Preview only: TalkBack reads the sheet title, which names the profile and the slot.
                .clearAndSetSemantics {},
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier
                    .onGloballyPositioned { ownCenter = it.boundsInWindow().center.y }
                    // A tap between two slots does not close the sheet.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .graphicsLayer {
                        val from = anchor.centerY - ownCenter
                        if (!from.isNaN()) translationY = from * (1f - progress())
                    },
                horizontalArrangement = Arrangement.spacedBy(Tokens.dockSpacing),
            ) {
                apps.forEachIndexed { i, app ->
                    val image = images[i]
                    // The outline crossfades from one slot to another when another is targeted.
                    val target by animateFloatAsState(if (i == index) 1f else 0f, Tokens.effectsDefault(), label = "target")
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .size(Tokens.dockSlotSize)
                            .clickable(interaction, indication = null) { onSlot(i) }
                            .pressScale(interaction, Offset(0.5f, 0.5f))
                            .drawWithContent {
                                drawContent()
                                val w = Tokens.targetBorder.toPx()
                                val alpha = progress().coerceIn(0f, 1f) * target
                                if (alpha > 0f) drawCircle(accent, radius = (size.minDimension - w) / 2, alpha = alpha, style = Stroke(w))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        // Slot emptied or filled with the sheet open: the old content gives way to the new one.
                        AnimatedContent(if (app == null) EmptySlot else image, transitionSpec = { ScreenTransitions.slotSwap() }, label = "slot") {
                            when (it) {
                                EmptySlot -> EmptySlotIcon()
                                is ImageBitmap -> Image(it, contentDescription = null, modifier = Modifier.size(Tokens.dockIconSize))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(Tokens.dockToIndicator - (Tokens.touchTarget - Tokens.indicatorHeight)))
            IndicatorPreview(profile, Modifier.graphicsLayer {
                val from = anchor.centerY - ownCenter
                if (!from.isNaN()) translationY = from * (1f - progress())
            })
            // Design: dock bottom margin (`space/indicatorBottom`) and 4 dp to the sheet.
            Spacer(Modifier.height(Tokens.indicatorBottom + Tokens.Space.xs))
        }
        SheetSurface(Modifier.weight(Tokens.dockSlotSheetWeight).fillMaxWidth(), fill = true, content = content)
    }
}
