package app.claudroid.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.claudroid.ui.glass.GlassTokens
import app.claudroid.ui.glass.LocalGlassSourceBackdrop
import app.claudroid.ui.glass.blurForLevel
import app.claudroid.ui.glass.sampleableBackdrop
import app.claudroid.ui.theme.AppColors
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.LocalGlassBlurLevel
import app.claudroid.ui.theme.LocalGlassEnabled
import app.claudroid.ui.theme.appColors
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.min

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
    // Paint the same warm gradient the page uses, not a flat canvas fill: the glass
    // material samples this base wherever the source node does not cover (behind the
    // composer, below the transcript) and a flat fill gives blur/refraction nothing.
    val colors = ClaudroidTheme.colors
    return rememberLayerBackdrop {
        drawRect(
            Brush.verticalGradient(
                listOf(colors.backgroundGradientTop, colors.backgroundGradientBottom),
            )
        )
        drawContent()
    }
}

/** Marks the scrolling content that the floating glass surfaces sample. */
fun Modifier.glassSource(state: GlassState): Modifier = layerBackdrop(state)

/**
 * Runs [content] while telling glass surfaces that [state] is the layer being recorded
 * above them. Used by [GlassSourceBox] and by sources that cannot switch to it (a
 * [androidx.compose.foundation.layout.Column] source).
 */
@Composable
fun GlassSourceContent(
    state: GlassState,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalGlassSourceBackdrop provides state, content = content)
}

/**
 * A [Box] that records its content as [state] for the floating glass outside it, and
 * marks that layer as in-recording for everything inside it. A glass control inside the
 * page (LiquidButton, LiquidToggle, glassSurface, Modifier.glass, GlassScrim) therefore
 * degrades to its static material instead of sampling its own source — a RenderNode
 * cycle that overflowed RenderThread's stack and crashed the settings pages.
 */
@Composable
fun GlassSourceBox(
    state: GlassState,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier.glassSource(state),
        contentAlignment = contentAlignment,
    ) {
        GlassSourceContent(state) {
            content()
        }
    }
}

/**
 * Backdrop for a pane that covers more than the captured page, such as the drawer
 * sheet. The page layer only records the scrolling content, not the window or the
 * floating chrome around it; where it has no pixels the pane would show only its
 * thin tint and the live content behind reads through sharply. The canvas base fills
 * the whole pane, the page stays on top, so the sheet is one opaque frosted surface
 * from top to bottom.
 */
@Composable
fun rememberPaneBackdrop(page: GlassState): Backdrop {
    val canvas = MaterialTheme.appColors.canvas
    val base = rememberCanvasBackdrop { drawRect(canvas) }
    return rememberCombinedBackdrop(base, page)
}

/**
 * Liquid glass on top of Backdrop (AndroidLiquidGlass).
 *
 * The material is deliberately thin: the tint is a light wash rather than an opaque
 * fill, so the blurred page stays visible through the surface. Depth comes from the
 * things a real pane of glass has and a flat translucent rect does not: an angled
 * specular rim ([Highlight]), a dark inner edge ([InnerShadow]) and a soft cast
 * shadow. The lens refraction is scaled from the surface's own shortest side, so a
 * 46dp pill warps the page around its whole edge while a tall sheet only warps its
 * border instead of turning into a fisheye.
 *
 * Below Android 12 (no RenderEffect) the material degrades to a translucent paper
 * gradient with the same rim and shadow, so the UI stays readable instead of showing
 * an unblurred, distracting copy. [alpha] thins the surface without changing its
 * structure; [tint] overrides the body colour when a surface needs more separation
 * from its backdrop (a menu read through glass, for example).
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
    val rim = glassRim(colors, materialAlpha)
    // This legacy wrapper is still used by a few surfaces (workspace, slash palette,
    // model sheets, settings chrome). It must obey the same global switch and blur
    // level as glassSurface; otherwise 外观 → 模糊 would silently skip those panes.
    val glassEnabled = LocalGlassEnabled.current
    val blurLevel = LocalGlassBlurLevel.current
    val sampled = sampleableBackdrop(state)

    if (sampled != null && glassEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        // In dark mode a white wash lifts the pane off the near-black page; paper would
        // only make it a slightly lighter grey. Light mode keeps the warm paper tint.
        val body = tint ?: if (dark) {
            Color.White.copy(alpha = 0.075f)
        } else {
            colors.paper.copy(alpha = 0.34f)
        }
        return this
            .drawBackdrop(
                backdrop = sampled,
                shape = { shape },
                effects = {
                    // Same saturation path and order as glassSurface, so this legacy
                    // wrapper cannot drift into the old grey, unsaturated material.
                    // Neutral brightness is 0 (additive offset), not 1 — 1 adds a full
                    // 255 and turns the sampled backdrop solid white.
                    colorControls(
                        brightness = GlassTokens.NeutralBrightness,
                        contrast = GlassTokens.NeutralContrast,
                        saturation = GlassTokens.Saturation,
                    )
                    blur(
                        radius = when (style) {
                            GlassStyle.regular -> 22.dp
                            GlassStyle.clear -> 11.dp
                        }.blurForLevel(blurLevel).toPx()
                    )
                    // Refraction is a RuntimeShader effect (API 33+); Backdrop skips it
                    // automatically on older versions. Height/amount scale with the
                    // surface so small buttons keep a pronounced edge and large sheets
                    // do not warp their whole interior.
                    val shortest = min(size.width, size.height)
                    lens(
                        refractionHeight = min(18.dp.toPx(), shortest * 0.34f),
                        refractionAmount = min(38.dp.toPx(), shortest * 0.70f),
                        depthEffect = true,
                        chromaticAberration = style == GlassStyle.regular,
                    )
                },
                highlight = {
                    Highlight(
                        width = 1.dp,
                        blurRadius = 0.6.dp,
                        alpha = if (dark) 0.08f else 0.20f,
                    )
                },
                shadow = {
                    Shadow(
                        radius = 16.dp,
                        offset = DpOffset(0.dp, 5.dp),
                        // Dark glass does not cast a glow: `ink` is near-white in the
                        // dark palette, so the old shadow drew a halo around every pane.
                        color = colors.ink,
                        alpha = if (dark) 0f else 0.12f,
                    )
                },
                innerShadow = {
                    InnerShadow(
                        radius = 7.dp,
                        offset = DpOffset(0.dp, 1.dp),
                        color = Color.Black,
                        alpha = if (dark) 0.10f else 0.05f,
                    )
                },
                onDrawSurface = {
                    drawRect(body.copy(alpha = body.alpha * materialAlpha))
                    // A soft sheen along the top half; the bottom stays clear so the
                    // backdrop reads through the pane instead of under a grey fill.
                    drawRect(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(
                                    alpha = (if (dark) 0.04f else 0.10f) * materialAlpha,
                                ),
                                Color.Transparent,
                            ),
                            endY = size.height * 0.62f,
                        )
                    )
                },
            )
            .clip(shape)
            .border(BorderStroke(1.dp, rim), shape)
    }

    // No captured layer, or Android < 12: keep a thin warm translucent material with
    // the same silhouette, rim and lift so the chrome does not change personality.
    val fallbackTop = if (dark) colors.paper.copy(alpha = 0.66f) else colors.paper.copy(alpha = 0.70f)
    val fallbackBottom = if (dark) colors.canvas.copy(alpha = 0.52f) else colors.surface1.copy(alpha = 0.54f)
    return this
        .shadow(
            elevation = if (dark) 0.dp else 10.dp,
            shape = shape,
            clip = false,
            ambientColor = colors.ink.copy(alpha = if (dark) 0f else 0.08f),
            spotColor = colors.ink.copy(alpha = if (dark) 0f else 0.12f),
        )
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(
                    fallbackTop.copy(alpha = fallbackTop.alpha * materialAlpha),
                    fallbackBottom.copy(alpha = fallbackBottom.alpha * materialAlpha),
                )
            )
        )
        .border(BorderStroke(1.dp, rim), shape)
}

/**
 * Angled rim light: bright at the top-left, transparent across the middle, and a
 * darker edge at the bottom-right. This is what reads as "glass" even when the
 * backdrop behind the surface is a flat colour.
 */
private fun glassRim(colors: AppColors, alpha: Float): Brush = Brush.linearGradient(
    colors = listOf(
        // Mirrors GlassTokens' quiet rim: an 0.8-alpha white line on a 40dp button
        // reads as a painted stroke, not a lit edge.
        Color.White.copy(alpha = (if (colors.dark) 0.18f else 0.26f) * alpha),
        Color.White.copy(alpha = (if (colors.dark) 0.04f else 0.06f) * alpha),
        (if (colors.dark) Color.Black else colors.sand)
            .copy(alpha = (if (colors.dark) 0.15f else 0.30f) * alpha),
    ),
)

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
    Box(
        modifier
            .size(size)
            .pressFeedback(shape = CircleShape, dragMorph = true)
            .glass(frostedState, CircleShape)
            .quietClickable(onClick = onClick),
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
    val glassEnabled = LocalGlassEnabled.current
    val blurLevel = LocalGlassBlurLevel.current
    val sampled = sampleableBackdrop(frostedState)
    val blur = if (
        sampled != null &&
        glassEnabled &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ) {
        Modifier.drawBackdrop(
            backdrop = sampled,
            shape = { RectangleShape },
            effects = { blur(radius = blurRadius.blurForLevel(blurLevel).toPx()) },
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
