package app.claudroid.ui.glass

import androidx.compose.runtime.Composable
import app.claudroid.ui.components.GlassState
import app.claudroid.ui.components.rememberGlassState

/**
 * The page layer a screen should sample.
 *
 * In the app, [MainActivity][app.claudroid.MainActivity] owns the single
 * `rememberLayerBackdrop()` instance and provides it through [LocalRootGlassBackdrop];
 * every screen gets that same layer, so the floating chrome and menus stay siblings of
 * the content that is being captured instead of sampling themselves.
 *
 * When no root layer is provided (isolated previews, tests), the screen falls back to
 * its own captured layer. [rememberGlassState] paints the canvas into that layer, which
 * is what keeps glass that overhangs the content from sampling transparent pixels.
 */
@Composable
fun rememberPageGlass(): GlassState =
    LocalRootGlassBackdrop.current ?: rememberGlassState()
