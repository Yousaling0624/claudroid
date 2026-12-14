package app.claudroid.ui.glass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Gaussian blur for a full-window modal scrim. Strong enough to dissolve page text
 * into soft colour while the sheet above keeps the page's shapes as context.
 */
internal val GlassScrimBlur = 24.dp

/**
 * Material parameters for one glass surface style.
 *
 * Colours are not duplicated here: the body tint, 1dp border and top sheen all read
 * [app.claudroid.ui.theme.ClaudroidColors]. Only the intensities live in this table,
 * so the dark fix (no glow, no white halo, gentler lens) is one reviewable place.
 */
@Immutable
internal data class GlassStyleTokens(
    val blurRadius: Dp,
    val vibrancy: Boolean,
    /** Maximum refraction band, clamped by [lensHeightFraction] of the shortest side. */
    val lensHeight: Dp,
    val lensHeightFraction: Float,
    /** Maximum refraction displacement, clamped by [lensAmountFraction]. */
    val lensAmount: Dp,
    val lensAmountFraction: Float,
    val lensChromaticAberration: Boolean,
    val tintAlpha: Float,
    val sheenAlpha: Float,
    val sheenHeightFraction: Float,
    val borderWidth: Dp,
    val borderAlpha: Float,
    val highlightWidth: Dp,
    val highlightBlurRadius: Dp,
    val highlightAlpha: Float,
    val shadowRadius: Dp,
    val shadowOffsetX: Dp = 0.dp,
    val shadowOffsetY: Dp,
    val shadowAlpha: Float,
    val innerShadowRadius: Dp,
    val innerShadowOffsetX: Dp = 0.dp,
    val innerShadowOffsetY: Dp,
    val innerShadowAlpha: Float,
    /** Body alpha when there is no backdrop, glass is disabled, or API < 31. */
    val fallbackTopAlpha: Float,
    val fallbackBottomAlpha: Float,
    val fallbackShadowElevation: Dp,
)

/**
 * Light material: warm paper tint, a soft ink shadow and a readable white rim.
 * Chrome is thin and refracting; Panel trades lens for readable tint; Popup is the
 * most opaque because a menu or dialog is read, not looked through.
 */
private val ChromeLight = GlassStyleTokens(
    blurRadius = 18.dp,
    vibrancy = true,
    lensHeight = 15.dp,
    lensHeightFraction = 0.32f,
    lensAmount = 26.dp,
    lensAmountFraction = 0.55f,
    lensChromaticAberration = true,
    tintAlpha = 0.34f,
    sheenAlpha = 0.22f,
    sheenHeightFraction = 0.60f,
    borderWidth = 1.dp,
    borderAlpha = 0.55f,
    highlightWidth = 1.dp,
    highlightBlurRadius = 0.6.dp,
    highlightAlpha = 0.35f,
    shadowRadius = 14.dp,
    shadowOffsetY = 5.dp,
    shadowAlpha = 0.12f,
    innerShadowRadius = 6.dp,
    innerShadowOffsetY = 1.dp,
    innerShadowAlpha = 0.06f,
    fallbackTopAlpha = 0.86f,
    fallbackBottomAlpha = 0.78f,
    fallbackShadowElevation = 8.dp,
)

private val PanelLight = GlassStyleTokens(
    blurRadius = 22.dp,
    vibrancy = true,
    lensHeight = 11.dp,
    lensHeightFraction = 0.22f,
    lensAmount = 18.dp,
    lensAmountFraction = 0.36f,
    lensChromaticAberration = false,
    tintAlpha = 0.52f,
    sheenAlpha = 0.16f,
    sheenHeightFraction = 0.60f,
    borderWidth = 1.dp,
    borderAlpha = 0.58f,
    highlightWidth = 1.dp,
    highlightBlurRadius = 0.6.dp,
    highlightAlpha = 0.28f,
    shadowRadius = 18.dp,
    shadowOffsetY = 6.dp,
    shadowAlpha = 0.12f,
    innerShadowRadius = 7.dp,
    innerShadowOffsetY = 1.dp,
    innerShadowAlpha = 0.06f,
    fallbackTopAlpha = 0.88f,
    fallbackBottomAlpha = 0.80f,
    fallbackShadowElevation = 10.dp,
)

private val PopupLight = GlassStyleTokens(
    blurRadius = 20.dp,
    vibrancy = true,
    lensHeight = 9.dp,
    lensHeightFraction = 0.18f,
    lensAmount = 14.dp,
    lensAmountFraction = 0.28f,
    lensChromaticAberration = false,
    tintAlpha = 0.62f,
    sheenAlpha = 0.12f,
    sheenHeightFraction = 0.50f,
    borderWidth = 1.dp,
    borderAlpha = 0.62f,
    highlightWidth = 1.dp,
    highlightBlurRadius = 0.6.dp,
    highlightAlpha = 0.25f,
    shadowRadius = 20.dp,
    shadowOffsetY = 6.dp,
    shadowAlpha = 0.14f,
    innerShadowRadius = 7.dp,
    innerShadowOffsetY = 1.dp,
    innerShadowAlpha = 0.05f,
    fallbackTopAlpha = 0.92f,
    fallbackBottomAlpha = 0.86f,
    fallbackShadowElevation = 12.dp,
)

/**
 * Dark material: the old material cast a shadow with `ink`, which is near-white in
 * the dark palette, so every pane sat in its own glow. Dark glass now has no cast
 * shadow at all; the pane is defined by a 1dp warm-white border at 8–12%, a very
 * faint top sheen and a stronger warm tint. The lens is roughly halved so the
 * near-black page does not smear into a grey band.
 */
private val ChromeDark = GlassStyleTokens(
    blurRadius = 16.dp,
    vibrancy = true,
    lensHeight = 10.dp,
    lensHeightFraction = 0.24f,
    lensAmount = 16.dp,
    lensAmountFraction = 0.40f,
    lensChromaticAberration = false,
    tintAlpha = 0.08f,
    sheenAlpha = 0.05f,
    sheenHeightFraction = 0.60f,
    borderWidth = 1.dp,
    borderAlpha = 0.10f,
    highlightWidth = 1.dp,
    highlightBlurRadius = 0.5.dp,
    // No perimeter highlight: on dark glass it is the white halo that made every
    // pane look lit from behind. The 1dp border and the top sheen carry the edge.
    highlightAlpha = 0f,
    shadowRadius = 0.dp,
    shadowOffsetY = 0.dp,
    shadowAlpha = 0f,
    innerShadowRadius = 5.dp,
    innerShadowOffsetY = 1.dp,
    innerShadowAlpha = 0.08f,
    fallbackTopAlpha = 0.90f,
    fallbackBottomAlpha = 0.84f,
    fallbackShadowElevation = 0.dp,
)

private val PanelDark = GlassStyleTokens(
    blurRadius = 20.dp,
    vibrancy = true,
    lensHeight = 8.dp,
    lensHeightFraction = 0.16f,
    lensAmount = 12.dp,
    lensAmountFraction = 0.26f,
    lensChromaticAberration = false,
    // The warm white tint is what keeps a dark panel from reading as flat grey.
    tintAlpha = 0.11f,
    sheenAlpha = 0.045f,
    sheenHeightFraction = 0.55f,
    borderWidth = 1.dp,
    borderAlpha = 0.10f,
    highlightWidth = 1.dp,
    highlightBlurRadius = 0.5.dp,
    highlightAlpha = 0f,
    shadowRadius = 0.dp,
    shadowOffsetY = 0.dp,
    shadowAlpha = 0f,
    innerShadowRadius = 6.dp,
    innerShadowOffsetY = 1.dp,
    innerShadowAlpha = 0.08f,
    fallbackTopAlpha = 0.91f,
    fallbackBottomAlpha = 0.85f,
    fallbackShadowElevation = 0.dp,
)

private val PopupDark = GlassStyleTokens(
    blurRadius = 18.dp,
    vibrancy = true,
    lensHeight = 6.dp,
    lensHeightFraction = 0.14f,
    lensAmount = 9.dp,
    lensAmountFraction = 0.22f,
    lensChromaticAberration = false,
    tintAlpha = 0.14f,
    sheenAlpha = 0.04f,
    sheenHeightFraction = 0.50f,
    borderWidth = 1.dp,
    borderAlpha = 0.12f,
    highlightWidth = 1.dp,
    highlightBlurRadius = 0.5.dp,
    highlightAlpha = 0f,
    shadowRadius = 0.dp,
    shadowOffsetY = 0.dp,
    shadowAlpha = 0f,
    innerShadowRadius = 5.dp,
    innerShadowOffsetY = 1.dp,
    innerShadowAlpha = 0.08f,
    fallbackTopAlpha = 0.93f,
    fallbackBottomAlpha = 0.88f,
    fallbackShadowElevation = 0.dp,
)

internal fun glassTokens(style: GlassSurfaceStyle, dark: Boolean): GlassStyleTokens =
    when (style) {
        GlassSurfaceStyle.Chrome -> if (dark) ChromeDark else ChromeLight
        GlassSurfaceStyle.Panel -> if (dark) PanelDark else PanelLight
        GlassSurfaceStyle.Popup -> if (dark) PopupDark else PopupLight
    }

/**
 * Applies the user's blur choice to a style's baseline radius.
 *
 * The four levels have to differ visibly on a real screen, not just in code: 0 is
 * handled before this (solid fallback), while 1/2/3 scale the token by 0.7/1/1.35.
 * Chrome's 18dp base therefore becomes 12.6 / 18 / 24.3dp, which is the range where
 * page text turns from legible-to-the-edge into a soft field.
 */
internal fun Dp.blurForLevel(level: Int): Dp = when (level.coerceIn(0, 3)) {
    0 -> 0.dp
    1 -> this * 0.70f
    3 -> this * 1.35f
    else -> this
}
