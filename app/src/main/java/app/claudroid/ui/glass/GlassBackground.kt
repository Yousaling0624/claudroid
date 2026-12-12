package app.claudroid.ui.glass

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import app.claudroid.ui.theme.ClaudroidTheme

/**
 * The page background: a very light warm vertical gradient instead of a flat fill.
 *
 * The delta is only a few RGB points (and a little stronger in dark mode); it is
 * meant to keep large glass panes from sitting on a dead-flat field, not to read as
 * a gradient. Glass tints are chosen against the top and bottom of this ramp.
 */
@Composable
fun Modifier.claudroidBackground(): Modifier {
    val colors = ClaudroidTheme.colors
    return background(
        Brush.verticalGradient(
            colors = listOf(colors.backgroundGradientTop, colors.backgroundGradientBottom),
        )
    )
}
