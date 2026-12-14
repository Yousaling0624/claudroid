package app.claudroid.ui.glass

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.claudroid.ui.theme.ClaudroidTheme

/**
 * The page background: a very light warm vertical gradient plus two almost-invisible
 * warm blooms.
 *
 * The blooms are functional, not decoration. Refraction and blur can only bend what is
 * behind the glass; on a dead-flat fill a lens pane looks like a plain translucent
 * rectangle. Keeping them at 4–6% means they never read as coloured spots, but the
 * moving edge of a big blur still has a gradient to displace.
 */
@Composable
fun Modifier.claudroidBackground(): Modifier = composed {
    val colors = ClaudroidTheme.colors
    val warm = colors.accent
    val topBloom = if (colors.dark) 0.045f else 0.060f
    val bottomBloom = if (colors.dark) 0.032f else 0.045f
    this
        .background(
            Brush.verticalGradient(
                colors = listOf(colors.backgroundGradientTop, colors.backgroundGradientBottom),
            )
        )
        .drawBehind {
            drawRect(
                Brush.radialGradient(
                    colors = listOf(warm.copy(alpha = topBloom), Color.Transparent),
                    center = Offset(size.width * 0.84f, size.height * 0.12f),
                    radius = size.minDimension * 0.58f,
                )
            )
            drawRect(
                Brush.radialGradient(
                    colors = listOf(warm.copy(alpha = bottomBloom), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.88f),
                    radius = size.minDimension * 0.62f,
                )
            )
        }
}
