package app.claudroid.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.claudroid.ui.theme.appColors
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/**
 * One screen's captured backdrop. The scrolling content mounts [Modifier.glassSource]
 * with this state and every floating surface consumes it through [Modifier.glass].
 *
 * Backdrop samples a composable layer, so overlays that must blur the page (slash
 * palette, model sheets, scrims) stay in the screen instead of a Dialog.
 */
typealias GlassState = LayerBackdrop

/** Visual weight of the glass material; call sites keep using the old vocabulary. */
enum class GlassStyle { regular, clear }

/**
 * Captures the page content for the liquid-glass surfaces above it. The canvas fill
 * is part of the layer: a surface that overhangs the captured content would otherwise
 * sample transparent pixels and read as a hole instead of glass.
 */
@Composable
fun rememberGlassState(): GlassState {
    val colors = MaterialTheme.appColors
    return rememberLayerBackdrop {
        drawRect(colors.canvas)
        drawContent()
    }
}

/** Marks the scrolling content that the floating glass surfaces sample. */
fun Modifier.glassSource(state: GlassState): Modifier = layerBackdrop(state)

/**
 * Liquid glass on top of Backdrop (AndroidLiquidGlass).
 *
 * Backdrop copies the background layer and applies vibrancy, blur and a lens
 * refraction. Those effects need Android 12+ (RenderEffect) and Android 13+ (lens
 * RuntimeShader); below that the material degrades to a translucent paper gradient so
 * the UI stays readable instead of showing an unblurred, distracting copy.
 *
 * The wrapper owns the app-specific parts: the shape, the warm tint, the hairline and
 * the lift shadow. [alpha] thins the surface without changing its structure.
 */
@Composable
fun Modifier.glass(
    state: GlassState?,
    shape: RoundedCornerShape,
    style: GlassStyle = GlassStyle.regular,
    tint: Color? = null,
    alpha: Float? = null,
): Modifier {
    val colors = MaterialTheme.appColors
    val dark = colors.dark
    val materialAlpha = alpha?.coerceIn(0f, 1f) ?: 1f

    val raised = this.shadow(
        elevation = 10.dp,
        shape = shape,
        clip = false,
        ambientColor = colors.ink.copy(alpha = if (dark) 0.30f else 0.10f),
        spotColor = colors.ink.copy(alpha = if (dark) 0.38f else 0.14f),
    )

    if (state != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val blurRadius = when (style) {
            GlassStyle.regular -> 12.dp
            GlassStyle.clear -> 6.dp
        }
        val surface = tint ?: colors.paper.copy(alpha = if (dark) 0.30f else 0.34f)
        return raised
            .drawBackdrop(
                backdrop = state,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(radius = blurRadius.toPx())
                    // Refraction is a RuntimeShader effect (API 33+); Backdrop skips it
                    // automatically on older versions.
                    lens(
                        refractionHeight = 10.dp.toPx(),
                        refractionAmount = 18.dp.toPx(),
                        chromaticAberration = true,
                    )
                },
                highlight = { Highlight.Default },
                shadow = {
                    Shadow(
                        radius = 12.dp,
                        color = colors.ink.copy(alpha = if (dark) 0.28f else 0.10f),
                    )
                },
                onDrawSurface = {
                    drawRect(surface.copy(alpha = surface.alpha * materialAlpha))
                },
            )
            .clip(shape)
            .border(1.dp, colors.sand.copy(alpha = 0.45f), shape)
    }

    // No captured layer, or Android < 12: keep the warm translucent material.
    return raised
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(
                    colors.paper.copy(alpha = (if (dark) 0.72f else 0.62f) * materialAlpha),
                    (if (dark) colors.canvas else colors.surface1)
                        .copy(alpha = (if (dark) 0.56f else 0.50f) * materialAlpha),
                )
            )
        )
        .border(1.dp, colors.sand.copy(alpha = 0.45f), shape)
}

/**
 * Round glass action used by the floating chrome. It is deliberately limited to
 * chrome: the drag morph is the tactile signature of a floating capsule, not of a
 * row inside a scrollable list.
 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    frostedState: GlassState?,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 20.dp,
    tint: Color = MaterialTheme.appColors.graphite,
) {
    val haptic = LocalHapticFeedback.current
    val glassTint = MaterialTheme.appColors.paper.copy(alpha = 0.16f)
    Box(
        modifier
            .size(size)
            .pressFeedback(shape = CircleShape, dragMorph = true)
            .glass(frostedState, CircleShape, tint = glassTint)
            .quietClickable {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Full-window scrim behind an in-window modal.
 *
 * Blur rather than glass on purpose: a full-screen lens would pay for refraction it
 * cannot show and would warp the whole page. Below Android 12 (no RenderEffect) the
 * scrim falls back to a translucent canvas wash.
 */
@Composable
fun GlassScrim(
    frostedState: GlassState?,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 26.dp,
    tintAlpha: Float = 0.34f,
    dimAlpha: Float = 0.14f,
) {
    val colors = MaterialTheme.appColors
    val blur = if (frostedState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.drawBackdrop(
            backdrop = frostedState,
            shape = { RectangleShape },
            effects = { blur(radius = blurRadius.toPx()) },
            onDrawSurface = { drawRect(colors.canvas.copy(alpha = tintAlpha)) },
        )
    } else {
        Modifier.background(colors.canvas.copy(alpha = 0.62f))
    }
    val dim = if (colors.dark) {
        // `ink` is near-white in the dark palette; dimming with it would lift the
        // whole backdrop to gray. Canvas is the dark neutral that belongs to the
        // palette, so the sheet stays dark and the card separation stays intact.
        colors.canvas.copy(alpha = (dimAlpha * 1.6f).coerceAtMost(0.5f))
    } else {
        colors.ink.copy(alpha = dimAlpha)
    }
    Box(
        modifier
            .then(blur)
            .background(dim)
            .pointerInput(onTap) {
                detectTapGestures { onTap() }
            }
    )
}
