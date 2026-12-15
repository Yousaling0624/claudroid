package app.claudroid.ui.glass

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import app.claudroid.ui.theme.ClaudroidColors
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.LocalGlassBlurLevel
import app.claudroid.ui.theme.LocalGlassEnabled
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.min

/**
 * The three weights of the glass material.
 *
 * The old `components.GlassStyle` stays untouched for the pages that still mount
 * their own backdrop; new code picks one of these semantic roles instead:
 *
 * - [Chrome] — floating controls: round buttons, pills, chips. Thinnest body and
 *   the strongest lens, because it is glanced at and never contains long text.
 * - [Panel] — large panes: cards, drawer faces, sheets. More tint for readability
 *   and a gentler lens so the interior does not warp.
 * - [Popup] — menus and dialog faces. The most opaque and the least refractive;
 *   these are read carefully and often sit over busy content.
 */
enum class GlassSurfaceStyle { Chrome, Panel, Popup }

/**
 * The page layer captured at the app root. `MainActivity` provides the same
 * `LayerBackdrop` that the legacy chrome samples, so a new glass surface no longer
 * captures its own layer per screen.
 *
 * Null means "no sampled page" (isolated previews, dialogs in another window, tests);
 * [glassSurface] then degrades to the translucent-solid material.
 */
val LocalRootGlassBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * Optional backdrop for a pane that is larger than the page layer, such as the
 * session drawer sheet. The page layer only covers the node that records it: on a
 * chat screen it stops above the composer, so a sheet sampling it by itself leaves
 * the bottom of the pane transparent and the live input bar reads through the thin
 * tint. A provider here can combine the page layer with an opaque base so the pane
 * covers the whole window.
 */
val LocalPaneBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * The layer an enclosing `.glassSource` is currently recording, set by
 * [app.claudroid.ui.components.GlassSourceContent] / [GlassSourceBox].
 *
 * A glass surface inside the same subtree must not sample that layer: drawBackdrop would
 * place the source's RenderNode inside its own display list, and RenderThread overflows
 * its stack in `RenderNode::prepareTreeImpl` when the layer is prepared. That crashed
 * every settings page with glass enabled (a LiquidToggle or LiquidButton in the page
 * body sampled the page layer that contained it).
 */
val LocalGlassSourceBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * Returns [candidate] unless it is the layer currently being recorded above us, in which
 * case the caller must take its static fallback instead of building a RenderNode cycle.
 */
@Composable
internal fun sampleableBackdrop(candidate: Backdrop?): Backdrop? {
    val recording = LocalGlassSourceBackdrop.current
    return if (candidate == null || candidate === recording) null else candidate
}

/**
 * The single entry point for new glass surfaces.
 *
 * Reads the root backdrop and [LocalGlassEnabled] from composition. Below Android 12
 * (no RenderEffect) or when glass is disabled, the material becomes a translucent
 * solid with the same silhouette, 1dp border and top sheen; it never falls back to an
 * unblurred copy of the page.
 *
 * [forceFallback] exists for surfaces that are drawn in another window, such as the
 * M3 `DropdownMenu` popup: the page layer was recorded in the activity window and its
 * coordinates are meaningless in the popup, so sampling it would put the page at the
 * wrong offset (or sample nothing). Those callers take the static material instead,
 * which still carries the same rim and light.
 *
 * The dark material deliberately has no cast shadow: the previous shadow colour was
 * `ink`, which is near-white in the dark palette, and read as a halo around every
 * pane. Dark depth now comes from the warm tint, the 1dp white border and the faint
 * top sheen only.
 */
@Composable
fun Modifier.glassSurface(
    style: GlassSurfaceStyle,
    shape: Shape = ClaudroidTheme.shapes.mediumShape,
    forceFallback: Boolean = false,
): Modifier {
    val colors = ClaudroidTheme.colors
    val tokens = glassTokens(style, colors.dark)
    val blurLevel = LocalGlassBlurLevel.current
    val backdrop = if (!forceFallback && LocalGlassEnabled.current) {
        sampleableBackdrop(LocalPaneBackdrop.current ?: LocalRootGlassBackdrop.current)
    } else {
        null
    }

    val material = if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.glassBackdrop(backdrop, colors, tokens, shape, tokens.blurRadius.blurForLevel(blurLevel))
    } else {
        Modifier.glassFallback(colors, tokens, shape)
    }
    // The material is built on the companion, so it must be appended to the caller's
    // chain. Returning `material` alone silently dropped every `.size()`, `.fillMaxSize()`
    // and `pressFeedback` placed before the glass: pills collapsed to their text, round
    // buttons to their glyph, and the bar's slots no longer lined up. Keep this `.then`.
    return this
        .then(material)
        .clip(shape)
        .glassRimBorder(shape, tokens)
}

/**
 * 1dp specular rim: white at the top-left, nearly clear at the bottom-right.
 *
 * A flat border makes a pane read as a cut-out sticker. The diagonal ramp is what
 * sells a lit glass edge even when the backdrop behind it is a flat colour, and it
 * survives the API<31 fallback because it is drawn outside the material.
 */
private fun Modifier.glassRimBorder(shape: Shape, tokens: GlassStyleTokens): Modifier =
    drawWithContent {
        drawContent()
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = Path().apply { addOutline(outline) }
        val brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = tokens.rimStartAlpha),
                Color.White.copy(alpha = tokens.rimMidAlpha),
                Color.White.copy(alpha = tokens.rimEndAlpha),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        drawPath(path, brush = brush, style = Stroke(width = tokens.borderWidth.toPx()))
    }

/**
 * The two details that make the pane feel like a slab rather than a gradient: a
 * hairline of light at the very top and a very faint dark band at the bottom.
 * Both are painted into the material, under the content.
 */
/**
 * Clips a draw block to the pane's silhouette. `drawBackdrop` clips the sampled layer
 * itself, but `onDrawSurface` callbacks and the fallback's edge rects paint directly on
 * the node's bounding box. Without this clip a round button gets square tint corners
 * and a straight 1dp white line across the top, outside the circle.
 */
internal fun DrawScope.clipToShape(shape: Shape, block: DrawScope.() -> Unit) {
    val path = Path().apply {
        addOutline(shape.createOutline(size, layoutDirection, this@clipToShape))
    }
    clipPath(path, block = block)
}

private fun DrawScope.drawGlassEdges(colors: ClaudroidColors, tokens: GlassStyleTokens) {
    val topHeight = GlassTokens.TopLineHeight.toPx()
    drawRect(
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = tokens.topLineAlpha),
            1f to Color.Transparent,
            startY = 0f,
            endY = topHeight,
        )
    )
    val bottomHeight = (size.height * GlassTokens.BottomEdgeFraction)
        .coerceIn(1f, GlassTokens.BottomEdgeMaxHeight.toPx())
    drawRect(
        Brush.verticalGradient(
            0f to Color.Transparent,
            1f to colors.shadow.copy(alpha = tokens.bottomEdgeAlpha),
            startY = size.height - bottomHeight,
            endY = size.height,
        )
    )
}

private fun Modifier.glassBackdrop(
    backdrop: Backdrop,
    colors: ClaudroidColors,
    tokens: GlassStyleTokens,
    shape: Shape,
    blurRadius: Dp,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        // Saturation first: a blurred-but-unsaturated backdrop is the grey film the
        // old material suffered from. `colorControls` replaces `vibrancy()`; stacking
        // both would oversaturate twice. `brightness` is an additive 0–1 offset — its
        // neutral value is 0, not 1; passing 1 clipped the backdrop to solid white.
        colorControls(
            brightness = GlassTokens.NeutralBrightness,
            contrast = GlassTokens.NeutralContrast,
            saturation = tokens.saturation,
        )
        blur(radius = blurRadius.toPx())
        // Refraction is a RuntimeShader effect (API 33+); Backdrop skips it on older
        // versions. Scale by the shortest side so a 46dp pill still bends its edge
        // while a tall sheet does not become a fisheye.
        val shortest = min(size.width, size.height)
        lens(
            refractionHeight = min(tokens.lensHeight.toPx(), shortest * tokens.lensHeightFraction),
            refractionAmount = min(tokens.lensAmount.toPx(), shortest * tokens.lensAmountFraction),
            depthEffect = tokens.lensDepth,
            chromaticAberration = tokens.lensChromaticAberration,
        )
    },
    highlight = {
        Highlight(
            width = tokens.highlightWidth,
            blurRadius = tokens.highlightBlurRadius,
            alpha = tokens.highlightAlpha,
        )
    },
    shadow = {
        Shadow(
            radius = tokens.shadowRadius,
            offset = DpOffset(tokens.shadowOffsetX, tokens.shadowOffsetY),
            color = colors.shadow,
            alpha = tokens.shadowAlpha,
        )
    },
    innerShadow = {
        InnerShadow(
            radius = tokens.innerShadowRadius,
            offset = DpOffset(tokens.innerShadowOffsetX, tokens.innerShadowOffsetY),
            color = colors.shadow,
            alpha = tokens.innerShadowAlpha,
        )
    },
    onDrawSurface = {
        clipToShape(shape) {
            drawRect(colors.glassTint.copy(alpha = tokens.tintAlpha))
            // Only the top of the pane catches light; the bottom stays clear so the
            // backdrop reads through the glass instead of under another grey fill.
            drawRect(
                Brush.verticalGradient(
                    colors = listOf(
                        colors.glassHighlight.copy(alpha = tokens.sheenAlpha),
                        Color.Transparent,
                    ),
                    endY = size.height * tokens.sheenHeightFraction,
                )
            )
            drawGlassEdges(colors, tokens)
        }
    },
)

/**
 * Translucent solid used when the page cannot be sampled or glass is disabled.
 * It keeps the same border, silhouette and top sheen, and is opaque enough that text
 * stays readable over unblurred content. Without the sheen the fallback reads as a
 * flat sticker — most visible on a menu, which is mostly surface and very little rim.
 */
private fun Modifier.glassFallback(
    colors: ClaudroidColors,
    tokens: GlassStyleTokens,
    shape: Shape,
): Modifier {
    // Start from `this`, not the companion: the dark tokens disable the cast shadow,
    // and returning a bare `Modifier` there dropped the caller's sizing chain too.
    val lift = if (tokens.shadowAlpha > 0f) {
        shadow(
            elevation = tokens.fallbackShadowElevation,
            shape = shape,
            clip = false,
            ambientColor = colors.shadow.copy(alpha = tokens.shadowAlpha * 0.6f),
            spotColor = colors.shadow.copy(alpha = tokens.shadowAlpha),
        )
    } else {
        this
    }
    return lift
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    colors.surface.copy(alpha = tokens.fallbackTopAlpha),
                    colors.surfaceRaised.copy(alpha = tokens.fallbackBottomAlpha),
                ),
            ),
            shape = shape,
        )
        // Same light as the sampled path: only the top catches the highlight, and it
        // fades out by `sheenHeightFraction`. Brush stops use fractions of the node
        // height, so the fallback needs no measured size.
        .background(
            Brush.verticalGradient(
                0f to colors.glassHighlight.copy(alpha = tokens.sheenAlpha),
                tokens.sheenHeightFraction to Color.Transparent,
            ),
            shape = shape,
        )
        // The fallback keeps the same slab cues as the sampled material: a top hairline
        // and a bottom inner edge, clipped to the silhouette so they never draw a
        // straight line outside a round button. They sit behind the content.
        .drawWithContent {
            clipToShape(shape) { drawGlassEdges(colors, tokens) }
            drawContent()
        }
}
