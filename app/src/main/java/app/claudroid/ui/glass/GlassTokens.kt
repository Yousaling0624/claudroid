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
 * Colours are not duplicated here: the body tint, border and sheen all read
 * [app.claudroid.ui.theme.ClaudroidColors]. Only the intensities live in this table,
 * so the whole material is one reviewable place.
 */
@Immutable
internal data class GlassStyleTokens(
    val blurRadius: Dp,
    /** Background saturation; 1.0 is untouched. Below ~1.2 glass reads as grey film. */
    val saturation: Float,
    /** Maximum refraction band, clamped by [lensHeightFraction] of the shortest side. */
    val lensHeight: Dp,
    val lensHeightFraction: Float,
    /** Maximum refraction displacement, clamped by [lensAmountFraction]. */
    val lensAmount: Dp,
    val lensAmountFraction: Float,
    /** Pulls the sampled content toward the pane centre, so the edge reads as thick glass. */
    val lensDepth: Boolean,
    val lensChromaticAberration: Boolean,
    val tintAlpha: Float,
    val sheenAlpha: Float,
    val sheenHeightFraction: Float,
    /** 1dp rim: bright top-left, quiet middle, nearly clear bottom-right. */
    val rimStartAlpha: Float,
    val rimMidAlpha: Float,
    val rimEndAlpha: Float,
    /** A hairline of light along the very top edge, independent of the broad sheen. */
    val topLineAlpha: Float,
    /** A faint dark band at the bottom edge, which is what makes the pane feel thick. */
    val bottomEdgeAlpha: Float,
    val borderWidth: Dp,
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
 * Every tunable number for the liquid-glass material, in one place.
 *
 * The radius range is deliberately 20–28dp: below 20 the page text behind a pill is
 * still legible as text (which reads as a translucent sticker), above 28 the backdrop
 * turns into flat fog. Saturation is applied with [colorControls], not `vibrancy()`;
 * stacking the two oversaturates the backdrop.
 *
 * Refraction uses the library's lens shader: [GlassStyleTokens.lensHeight] is the
 * width of the bent band at the edge, [lensAmount] the displacement there, and
 * `lensDepth` adds a centre-ward pull so the pane reads as a thick lens instead of a
 * wavy outline. Small chrome gets the strongest values; panels keep a gentler edge so
 * long text inside is not warped.
 */
internal object GlassTokens {
    /** Saturation for every style. 1.2–1.4 is the visible-but-not-poster range. */
    const val Saturation = 1.30f

    /**
     * Neutral values for `colorControls`. `brightness` is an additive offset in
     * 0–1 units, so 0 is unchanged and 1 adds a full 255 to every channel — which
     * clips the sampled backdrop to solid white and made every glass pane a white
     * sticker. `contrast`/`saturation` use 1 as neutral.
     */
    const val NeutralBrightness = 0f
    const val NeutralContrast = 1f

    /**
     * Rim highlight is white at these stops, independent of the theme. Keep the
     * top-left edge a quiet sheen rather than a painted white line: on a 40–44dp
     * button a 0.3+ alpha stroke reads as a white stroke before it reads as glass.
     */
    const val RimHighlight = 0.26f
    const val RimMid = 0.08f
    const val RimEnd = 0.03f

    /**
     * Thickness of the top light hairline and the bottom inner-edge band. The top
     * line is a single hairline; at 2dp it was a visible white bar across every
     * pill and button.
     */
    val TopLineHeight = 1.dp
    val BottomEdgeMaxHeight = 10.dp
    const val BottomEdgeFraction = 0.12f

    /** Kyant0 LiquidButton defaults (48dp row, 16dp side padding, 2dp blur, 12/24dp lens). */
    val LiquidButtonHeight = 48.dp
    val LiquidButtonPadding = 16.dp
    val LiquidButtonSpacing = 8.dp
    val LiquidButtonBlur = 2.dp
    val LiquidButtonLensHeight = 12.dp
    val LiquidButtonLensAmount = 24.dp
    val LiquidButtonDragScale = 4.dp

    /** Kyant0 LiquidToggle geometry and drag physics (official 64×28 track, 40×24 thumb). */
    val LiquidToggleWidth = 64.dp
    val LiquidToggleHeight = 28.dp
    val LiquidToggleThumbWidth = 40.dp
    val LiquidToggleThumbHeight = 24.dp
    val LiquidToggleDragWidth = 20.dp
    val LiquidToggleInset = 2.dp
    val LiquidToggleBlur = 8.dp
    val LiquidToggleLensHeight = 5.dp
    val LiquidToggleLensAmount = 10.dp
    val LiquidToggleShadowRadius = 4.dp
    val LiquidToggleInnerShadowRadius = 4.dp

    private val ChromeLight = GlassStyleTokens(
        blurRadius = 22.dp,
        saturation = Saturation,
        lensHeight = 18.dp,
        lensHeightFraction = 0.34f,
        lensAmount = 38.dp,
        lensAmountFraction = 0.70f,
        lensDepth = true,
        lensChromaticAberration = true,
        tintAlpha = 0.20f,
        sheenAlpha = 0.08f,
        sheenHeightFraction = 0.48f,
        rimStartAlpha = RimHighlight,
        rimMidAlpha = RimMid,
        rimEndAlpha = RimEnd,
        topLineAlpha = 0.16f,
        bottomEdgeAlpha = 0.08f,
        borderWidth = 1.dp,
        highlightWidth = 1.dp,
        highlightBlurRadius = 0.6.dp,
        highlightAlpha = 0.20f,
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
        blurRadius = 26.dp,
        saturation = Saturation,
        lensHeight = 14.dp,
        lensHeightFraction = 0.24f,
        lensAmount = 26.dp,
        lensAmountFraction = 0.36f,
        lensDepth = true,
        lensChromaticAberration = false,
        tintAlpha = 0.32f,
        sheenAlpha = 0.06f,
        sheenHeightFraction = 0.50f,
        rimStartAlpha = 0.22f,
        rimMidAlpha = 0.06f,
        rimEndAlpha = 0.025f,
        topLineAlpha = 0.14f,
        bottomEdgeAlpha = 0.09f,
        borderWidth = 1.dp,
        highlightWidth = 1.dp,
        highlightBlurRadius = 0.6.dp,
        highlightAlpha = 0.16f,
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
        blurRadius = 24.dp,
        saturation = Saturation,
        lensHeight = 10.dp,
        lensHeightFraction = 0.18f,
        lensAmount = 18.dp,
        lensAmountFraction = 0.28f,
        lensDepth = true,
        lensChromaticAberration = false,
        tintAlpha = 0.42f,
        sheenAlpha = 0.05f,
        sheenHeightFraction = 0.45f,
        rimStartAlpha = 0.20f,
        rimMidAlpha = 0.055f,
        rimEndAlpha = 0.02f,
        topLineAlpha = 0.12f,
        bottomEdgeAlpha = 0.08f,
        borderWidth = 1.dp,
        highlightWidth = 1.dp,
        highlightBlurRadius = 0.6.dp,
        highlightAlpha = 0.14f,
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
     * Dark material: a warm white tint at 6–10% (never grey), a 1dp rim that is bright
     * at the top-left and fades to 5%, and no cast shadow. The old shadow used `ink`,
     * which is near-white in the dark palette, so every pane sat in its own halo.
     */
    private val ChromeDark = GlassStyleTokens(
        blurRadius = 20.dp,
        saturation = Saturation,
        lensHeight = 16.dp,
        lensHeightFraction = 0.30f,
        lensAmount = 32.dp,
        lensAmountFraction = 0.60f,
        lensDepth = true,
        lensChromaticAberration = false,
        tintAlpha = 0.08f,
        sheenAlpha = 0.05f,
        sheenHeightFraction = 0.48f,
        rimStartAlpha = 0.20f,
        rimMidAlpha = 0.05f,
        rimEndAlpha = 0.02f,
        topLineAlpha = 0.10f,
        bottomEdgeAlpha = 0.16f,
        borderWidth = 1.dp,
        highlightWidth = 1.dp,
        highlightBlurRadius = 0.5.dp,
        highlightAlpha = 0.08f,
        shadowRadius = 0.dp,
        shadowOffsetY = 0.dp,
        shadowAlpha = 0f,
        innerShadowRadius = 5.dp,
        innerShadowOffsetY = 1.dp,
        innerShadowAlpha = 0.10f,
        fallbackTopAlpha = 0.90f,
        fallbackBottomAlpha = 0.84f,
        fallbackShadowElevation = 0.dp,
    )

    private val PanelDark = GlassStyleTokens(
        blurRadius = 24.dp,
        saturation = Saturation,
        lensHeight = 12.dp,
        lensHeightFraction = 0.22f,
        lensAmount = 22.dp,
        lensAmountFraction = 0.32f,
        lensDepth = true,
        lensChromaticAberration = false,
        tintAlpha = 0.10f,
        sheenAlpha = 0.04f,
        sheenHeightFraction = 0.45f,
        rimStartAlpha = 0.18f,
        rimMidAlpha = 0.04f,
        rimEndAlpha = 0.02f,
        topLineAlpha = 0.08f,
        bottomEdgeAlpha = 0.15f,
        borderWidth = 1.dp,
        highlightWidth = 1.dp,
        highlightBlurRadius = 0.5.dp,
        highlightAlpha = 0.06f,
        shadowRadius = 0.dp,
        shadowOffsetY = 0.dp,
        shadowAlpha = 0f,
        innerShadowRadius = 6.dp,
        innerShadowOffsetY = 1.dp,
        innerShadowAlpha = 0.10f,
        fallbackTopAlpha = 0.91f,
        fallbackBottomAlpha = 0.85f,
        fallbackShadowElevation = 0.dp,
    )

    private val PopupDark = GlassStyleTokens(
        blurRadius = 22.dp,
        saturation = Saturation,
        lensHeight = 9.dp,
        lensHeightFraction = 0.16f,
        lensAmount = 15.dp,
        lensAmountFraction = 0.24f,
        lensDepth = true,
        lensChromaticAberration = false,
        tintAlpha = 0.10f,
        sheenAlpha = 0.03f,
        sheenHeightFraction = 0.42f,
        rimStartAlpha = 0.16f,
        rimMidAlpha = 0.035f,
        rimEndAlpha = 0.015f,
        topLineAlpha = 0.07f,
        bottomEdgeAlpha = 0.14f,
        borderWidth = 1.dp,
        highlightWidth = 1.dp,
        highlightBlurRadius = 0.5.dp,
        highlightAlpha = 0.05f,
        shadowRadius = 0.dp,
        shadowOffsetY = 0.dp,
        shadowAlpha = 0f,
        innerShadowRadius = 5.dp,
        innerShadowOffsetY = 1.dp,
        innerShadowAlpha = 0.09f,
        fallbackTopAlpha = 0.93f,
        fallbackBottomAlpha = 0.88f,
        fallbackShadowElevation = 0.dp,
    )

    fun tokens(style: GlassSurfaceStyle, dark: Boolean): GlassStyleTokens = when (style) {
        GlassSurfaceStyle.Chrome -> if (dark) ChromeDark else ChromeLight
        GlassSurfaceStyle.Panel -> if (dark) PanelDark else PanelLight
        GlassSurfaceStyle.Popup -> if (dark) PopupDark else PopupLight
    }
}

internal fun glassTokens(style: GlassSurfaceStyle, dark: Boolean): GlassStyleTokens =
    GlassTokens.tokens(style, dark)

/**
 * Applies the user's blur choice to a style's baseline radius.
 *
 * The four levels have to differ visibly on a real screen, not just in code: 0 is
 * handled before this (solid fallback), while 1/2/3 scale the token by 0.7/1/1.35.
 * Chrome's 22dp base therefore becomes 15.4 / 22 / 29.7dp, which is the range where
 * page text turns from legible-to-the-edge into a soft field.
 */
/**
 * Blur presets must read as three visibly different materials: low is a light haze,
 * medium is the token radius, high doubles it. 0 is the "off" row in settings.
 */
internal fun Dp.blurForLevel(level: Int): Dp = when (level.coerceIn(0, 3)) {
    0 -> 0.dp
    1 -> this * 0.40f
    3 -> this * 2.00f
    else -> this
}

/** Multiplier for surfaces with a fixed blur recipe (LiquidButton/LiquidToggle). */
internal fun blurScaleForLevel(level: Int): Float = when (level.coerceIn(0, 3)) {
    0 -> 0f
    1 -> 0.5f
    3 -> 2f
    else -> 1f
}
