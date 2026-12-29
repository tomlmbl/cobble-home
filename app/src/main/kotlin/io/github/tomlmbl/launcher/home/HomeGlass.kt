package io.github.tomlmbl.launcher.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import io.github.tomlmbl.launcher.ui.GlassArea
import io.github.tomlmbl.launcher.ui.GlassMotion
import io.github.tomlmbl.launcher.ui.GlassScene
import io.github.tomlmbl.launcher.ui.GlassSender
import io.github.tomlmbl.launcher.ui.GlassSurface
import io.github.tomlmbl.launcher.ui.HomeReveal
import io.github.tomlmbl.launcher.ui.Tokens
import io.github.tomlmbl.launcher.ui.groupedAreas
import io.github.tomlmbl.launcher.ui.moved

/**
 * Areas of Home's glass at the current frame: each element's area where it is laid out, moved by Home's draw-time
 * transforms with the same formulas as their drawing ([arrive], the reveal, Home's offset and opacity); the rows of
 * a group joined, after their own motion (rows not yet arrived are left out of the block).
 */
internal fun homeGlassAreas(
    scene: GlassScene,
    arrival: UnlockArrival,
    reveal: HomeReveal,
    revealProgress: Float,
    /** Reveal center in the window; null: center of [homeBounds]. */
    revealPivot: Offset?,
    homeBounds: Rect,
    rootSize: IntSize,
    /** Blur of the whole wallpaper behind an opening app, as a share of the glass radius. */
    wallpaperBlur: Float = 0f,
): List<GlassArea> {
    val home = scene.home ?: return emptyList()
    val homeAlpha = home.alpha()
    val offsetY = home.offsetY()
    val revealScale = reveal.scale(revealProgress)
    val revealAlpha = reveal.alpha(revealProgress)
    val revealCenter = revealPivot ?: homeBounds.center
    val arrivalPivot = Offset(rootSize.width / 2f, rootSize.height * arrival.pivotY)
    val whole = GlassArea(Rect(0f, 0f, rootSize.width.toFloat(), rootSize.height.toFloat()), List(4) { 0f }, homeAlpha, wallpaperBlur)
    return (if (wallpaperBlur > 0f) listOf(whole) else emptyList()) + groupedAreas(scene.sources.keys) { source ->
        val area = source.current() ?: return@groupedAreas null
        val p = home.arrival(source.rank)
        area.moved(GlassMotion(arrival.scale(p), arrival.alpha(p), arrivalPivot, offsetY, homeAlpha, revealScale, revealCenter, revealAlpha))
    }
}

/** Sends Home's glass areas to [surface] (see [GlassSender]). [scene] null or [settled] false: no glass. */
@Composable
internal fun HomeGlassRegions(
    surface: GlassSurface,
    scene: GlassScene?,
    settled: () -> Boolean,
    reveal: () -> HomeReveal,
    revealPivot: () -> Offset?,
    revealProgress: () -> Float,
    homeBounds: () -> Rect,
    rootSize: () -> IntSize,
) {
    GlassSender(surface, scene) {
        if (scene == null || !settled()) emptyList()
        else {
            val spec = reveal()
            val progress = revealProgress()
            homeGlassAreas(
                scene, Tokens.unlockArrival, spec, progress, revealPivot(), homeBounds(), rootSize(),
                wallpaperBlur = if (spec.wallpaperBlur) spec.blurShare(progress) * (spec.blur / Tokens.glassBlur) else 0f,
            )
        }
    }
}
