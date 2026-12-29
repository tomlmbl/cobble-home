package io.github.tomlmbl.launcher.ui

import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

/**
 * Current screen behind a sheet: blurred as a whole by [level] (0 to 1), read at each frame, with the radius of the
 * wallpaper's blur. The wallpaper is not part of it: it is blurred by the system layer under Home's window. As in
 * Launcher3 on Android 17 QPR2, which blurs its workspace along with the wallpaper behind the app list. Clamped at the
 * edges: the screen's full-size veils would otherwise fade there, leaving a lighter border.
 */
fun Modifier.blurredBehindSheet(level: () -> Float) = graphicsLayer {
    val px = Tokens.windowBlur.toPx() * level()
    renderEffect = if (px >= 0.5f) BlurEffect(px, px, TileMode.Clamp) else null
}

/**
 * True while the system allows cross-window blur (battery saver, developer option, device); otherwise sheets use
 * their opaque surface.
 */
@Composable
fun rememberCrossWindowBlurEnabled(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(WindowManager::class.java) }
    var enabled by remember { mutableStateOf(manager.isCrossWindowBlurEnabled) }
    DisposableEffect(manager) {
        val listener = java.util.function.Consumer<Boolean> { enabled = it }
        manager.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
        onDispose { manager.removeCrossWindowBlurEnabledListener(listener) }
    }
    return enabled
}
