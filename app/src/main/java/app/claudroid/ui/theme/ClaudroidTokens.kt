package app.claudroid.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The new-generation color roles.
 *
 * Every value is derived from the existing warm-paper palette so the two token
 * vocabularies cannot drift apart:
 *
 * | new role | legacy source (light) | legacy source (dark) |
 * | --- | --- | --- |
 * | `background` | `canvas` | `canvas` (`#1C1B1A`, warm near-black) |
 * | `surface` | `paper` — cards, composer, drawer body | `paper` |
 * | `surfaceRaised` | `surface1` — emphasis fill for selected rows, bubbles, raised quiet fills | `surface1` |
 * | `glassTint` | `paper` | `ink` — warm white at low alpha |
 * | `glassBorder` | `sand` | white |
 * | `glassHighlight` | white | `ink` (warm white) |
 * | `textPrimary` | `ink` | `ink` |
 * | `textSecondary` | `graphite` | `graphite` |
 * | `textTertiary` | `stone` | `stone` |
 * | `accent` | `orange` (`#D97757`) | `orange` |
 * | `accentSoft` | `orangeSoft` | `orangeSoft` |
 * | `danger` | `error` | `error` |
 * | `shadow` | `ink` | black |
 *
 * `surface` is the paper material that cards and composer sit on; `surfaceRaised`
 * is the one-step-stronger warm fill used for emphasis (selected rows, user bubbles,
 * quiet raised rows). The flat design has no colour lighter than paper, so physical
 * elevation still comes from a hairline border and a soft shadow rather than a
 * lighter grey. In dark mode `surface` and `surfaceRaised` coincide, exactly as
 * `paper` and `surface1` do in the legacy palette.
 *
 * New code should read these through `ClaudroidTheme.colors`. `MaterialTheme.appColors`
 * continues to serve the pages that have not migrated yet.
 */
@Immutable
data class ClaudroidColors(
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val glassTint: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val danger: Color,
    val shadow: Color,
    /** Top of the page gradient; the warm, slightly lifted end of the wash. */
    val backgroundGradientTop: Color,
    /** Bottom of the page gradient; a few RGB points darker, never a visible band. */
    val backgroundGradientBottom: Color,
    val dark: Boolean,
)

internal val LightClaudroidColors = ClaudroidColors(
    background = Color(0xFFF8F4ED),
    surface = Color(0xFFFBF9F4),
    surfaceRaised = Color(0xFFF0EAE0),
    glassTint = Color(0xFFFBF9F4),
    glassBorder = Color(0xFFDDD2BD),
    glassHighlight = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF2D2520),
    textSecondary = Color(0xFF5A4F44),
    textTertiary = Color(0xFF74695E),
    accent = Color(0xFFD97757),
    accentSoft = Color(0xFFF2DDD0),
    onAccent = Color(0xFFFFFBF7),
    danger = Color(0xFFA8412F),
    shadow = Color(0xFF2D2520),
    backgroundGradientTop = Color(0xFFF8F4ED),
    backgroundGradientBottom = Color(0xFFF4EDE2),
    dark = false,
)

internal val DarkClaudroidColors = ClaudroidColors(
    // Warm near-black. Pure black and blue-grey both kill the paper feel; the dark
    // theme has to stay a dim room made of the same warm materials.
    background = Color(0xFF1C1B1A),
    surface = Color(0xFF2C2C2A),
    surfaceRaised = Color(0xFF2C2C2A),
    // `ink` is the palette's warm white. A warm wash lifts a pane off the near-black
    // page without the grey film that a neutral white tint produces.
    glassTint = Color(0xFFF5F4EF),
    glassBorder = Color(0xFFFFFFFF),
    glassHighlight = Color(0xFFF5F4EF),
    textPrimary = Color(0xFFF5F4EF),
    textSecondary = Color(0xFFC3C2B7),
    textTertiary = Color(0xFF97958A),
    accent = Color(0xFFD97757),
    accentSoft = Color(0xFF4A352A),
    onAccent = Color(0xFF2A1209),
    danger = Color(0xFFE9A08F),
    shadow = Color(0xFF000000),
    backgroundGradientTop = Color(0xFF22201E),
    backgroundGradientBottom = Color(0xFF1A1918),
    dark = true,
)

/** The four-step corner scale used by new code. */
@Immutable
data class ClaudroidShapes(
    /** Chips, small tags, icon tiles. Replaces legacy `Radii.xs`. */
    val small: Dp = 12.dp,
    /** Buttons, cards, menus. Replaces legacy `Radii.md`. */
    val medium: Dp = 20.dp,
    /** Sheets, drawers, dialogs. Replaces legacy `Radii.xl`. */
    val large: Dp = 28.dp,
) {
    val smallShape: Shape get() = RoundedCornerShape(small)
    val mediumShape: Shape get() = RoundedCornerShape(medium)
    val largeShape: Shape get() = RoundedCornerShape(large)

    /** Capsules and round chrome buttons. */
    val fullShape: Shape get() = CircleShape
}

/** The 4/8/12/16/24/32 rhythm used by new code. */
@Immutable
data class ClaudroidSpacing(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
)

/**
 * App-wide glass switch. `false` makes every new glass surface fall back to the
 * translucent-solid material; it also covers devices without RenderEffect.
 */
val LocalGlassEnabled = staticCompositionLocalOf { true }

internal val LocalClaudroidColors = staticCompositionLocalOf { LightClaudroidColors }
internal val LocalClaudroidShapes = staticCompositionLocalOf { ClaudroidShapes() }
internal val LocalClaudroidSpacing = staticCompositionLocalOf { ClaudroidSpacing() }

/**
 * Token facade for the new UI generation.
 *
 * This object coexists with the `ClaudroidTheme(themeMode, glassEnabled, content)`
 * composable: the composable installs these values, and new code reads them from
 * here. Prefer it over mixing `MaterialTheme.appColors`, `Radii` and `Spacing` in a
 * single file; the old vocabulary remains for pages that have not migrated yet.
 */
object ClaudroidTheme {
    val colors: ClaudroidColors
        @Composable
        @ReadOnlyComposable
        get() = LocalClaudroidColors.current

    val shapes: ClaudroidShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalClaudroidShapes.current

    val spacing: ClaudroidSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalClaudroidSpacing.current
}
