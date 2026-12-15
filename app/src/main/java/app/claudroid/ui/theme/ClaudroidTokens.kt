package app.claudroid.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified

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
 * | `success` | `success` — host and engine "ready" dots | `success` |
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
    /**
     * High-signal red for error banners. [danger] stays the muted text/icon role used
     * inside cards and destructive menu rows; an error notice needs a colour that still
     * reads as an alert on a 12% tinted fill, which the muted role does not.
     */
    val alert: Color,
    /** Ready / online dots. Text never uses this role. */
    val success: Color,
    val shadow: Color,
    /** Top of the page gradient; the warm, slightly lifted end of the wash. */
    val backgroundGradientTop: Color,
    /** Bottom of the page gradient; a few RGB points darker, never a visible band. */
    val backgroundGradientBottom: Color,
    val dark: Boolean,
) {
    /**
     * The 1dp hairline for solid content: cards, chips, fields and thumbnails.
     *
     * [glassBorder] is a rim light tuned for translucent material — warm sand in
     * light mode, pure white in dark. Painted at full strength on an opaque surface
     * in dark mode it reads as a hard white frame, so solid content takes the same
     * token at the weight the glass rims already use (14%). Light mode keeps the
     * sand edge as-is. Glass itself must keep [glassBorder] and its own alpha.
     */
    val solidBorder: Color
        get() = if (dark) glassBorder.copy(alpha = 0.14f) else glassBorder
}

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
    alert = Color(0xFFE5534B),
    success = Color(0xFF5F8F53),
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
    // Same hue, lifted for dark surfaces: #E5534B on a 12% tinted near-black fill
    // lands under 4.5:1, so the banner text would fail exactly where it matters.
    alert = Color(0xFFF08A7E),
    success = Color(0xFF8FBF83),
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
 * Component dimensions that are not part of the spacing rhythm.
 *
 * The floating chrome, the composer and the menus all need a few fixed sizes that
 * are neither a gap nor a corner radius. Keeping them here means a component file
 * reads as layout logic instead of a list of magic numbers, and the 44dp touch target
 * (the accessibility floor for the round buttons) is defined exactly once.
 */
@Immutable
data class ClaudroidSizes(
    /** A type-safe zero for `mutableStateOf` and offset arithmetic. */
    val zero: Dp = 0.dp,
    /** Round buttons in the floating top bar. 44dp is the minimum comfortable target. */
    val chromeButton: Dp = 44.dp,
    val chromeIcon: Dp = 20.dp,
    /** The bar row itself, below the status-bar inset. */
    val topBarHeight: Dp = 60.dp,
    val topBarHorizontalPadding: Dp = 12.dp,
    val topBarVerticalPadding: Dp = 8.dp,
    val topBarGap: Dp = 6.dp,
    val titleMenuWidth: Dp = 236.dp,
    val titleMenuVerticalOffset: Dp = 6.dp,
    val titlePillHorizontalPadding: Dp = 14.dp,
    val titleChevron: Dp = 12.dp,
    /** The status dot in the title pill's running line. */
    val titleDot: Dp = 2.4.dp,
    /** The model pill never grows past this, so the title keeps a readable share. */
    val modelPillMaxWidth: Dp = 172.dp,
    val modelPillHorizontalPadding: Dp = 12.dp,
    val modelPillMark: Dp = 12.dp,
    val modelPillChevron: Dp = 11.dp,
    /** Wide enough for a long mapped id to wrap onto a second line in the menu header. */
    val modelMenuWidth: Dp = 296.dp,
    val modelMenuMaxHeight: Dp = 420.dp,
    /** Session drawer: header capsule, primary action, search field, history rows, footer. */
    val drawerHeaderHeight: Dp = 56.dp,
    val drawerBrandMark: Dp = 18.dp,
    val drawerPrimaryHeight: Dp = 52.dp,
    val drawerSearchHeight: Dp = 44.dp,
    val drawerSearchIcon: Dp = 16.dp,
    val drawerRowHeight: Dp = 52.dp,
    val drawerRowIcon: Dp = 16.dp,
    val drawerMoreButton: Dp = 30.dp,
    val drawerEmptyMark: Dp = 26.dp,
    val drawerFooterHeight: Dp = 46.dp,
    /** Landing host bar: a 32dp glass pill with a glyph and a status dot. */
    val hostPillHeight: Dp = 32.dp,
    val hostPillIcon: Dp = 14.dp,
    val hostCwdPillMaxWidth: Dp = 180.dp,
    /** Anchored host / directory pickers. */
    val hostPickerWidth: Dp = 300.dp,
    val pickerAnchorGap: Dp = 6.dp,
    val pickerRowMinHeight: Dp = 52.dp,
    val pickerActionHeight: Dp = 44.dp,
    val pickerDirRowHeight: Dp = 44.dp,
    val pickerMaxHeightFraction: Float = 0.6f,
    /** Attach / send / stop buttons inside the composer. */
    val composerAction: Dp = 40.dp,
    /** Inner row height before the field grows; keeps one-line composer compact. */
    val composerMinHeight: Dp = 40.dp,
    val composerInset: Dp = 6.dp,
    val composerHorizontalPadding: Dp = 14.dp,
    val composerVerticalPadding: Dp = 8.dp,
    val composerFieldHorizontal: Dp = 6.dp,
    val composerFieldVertical: Dp = 8.dp,
    val composerIcon: Dp = 19.dp,
    val composerStopIcon: Dp = 16.dp,
    val composerEditIcon: Dp = 14.dp,
    val composerCancelIcon: Dp = 13.dp,
    val queueCancelIcon: Dp = 12.dp,
    val composerFocusBorder: Dp = 1.5.dp,
    val composerFootnoteGap: Dp = 5.dp,
    /** Fades the transcript into the page behind the floating composer and its footnote. */
    val composerOverlayFade: Dp = 148.dp,
    /** Picked attachments: a square thumbnail in the composer tray, larger in a bubble. */
    val attachmentTile: Dp = 48.dp,
    val messageAttachmentTile: Dp = 64.dp,
    val attachmentTileIcon: Dp = 20.dp,
    /** A non-image chip stays readable without pushing the next attachment off-screen. */
    val attachmentFileMaxWidth: Dp = 180.dp,
    /** The × badge sitting on the tile's top-right corner. */
    val attachmentRemove: Dp = 24.dp,
    val attachmentRemoveIcon: Dp = 12.dp,
    val attachmentRemoveInset: Dp = 3.dp,
    val slashPaletteMaxHeight: Dp = 300.dp,
    /** Inline remote-permission cards: the round glyph tile and the question list cap. */
    val permissionIconTile: Dp = 34.dp,
    val permissionIconGlyph: Dp = 17.dp,
    /** The question list scrolls inside the card instead of pushing the composer away. */
    val permissionQuestionsMaxHeight: Dp = 320.dp,
    /** Radio / checkbox indicator on a question option. */
    val permissionOptionIndicator: Dp = 16.dp,
    val permissionOptionIndicatorInner: Dp = 6.dp,
    /** The checkbox is a rounded square; 5dp is the smallest radius that still reads as one. */
    val permissionOptionRadius: Dp = 5.dp,
    val permissionBusyIndicator: Dp = 15.dp,
    val queueCancel: Dp = 28.dp,
    val welcomeHalo: Dp = 62.dp,
    val welcomeMark: Dp = 24.dp,
    val welcomeGap: Dp = 14.dp,
    val engineDot: Dp = 6.dp,
    val engineDotGap: Dp = 9.dp,
    /** Keeps the landing greeting in the optical centre above the composer overlay. */
    val homeContentBottomInset: Dp = 156.dp,
    // ------------------------------------------------------------ settings pages
    //
    // The settings shell is shared by every settings page and, later, the remote-host
    // and backup pages. These live here instead of in the page files so the 76dp top
    // inset and the 44dp back button cannot drift between pages.
    //
    /** Content starts below the floating 44dp back capsule plus its breathing room. */
    val settingsContentTopInset: Dp = 76.dp,
    val settingsContentBottomInset: Dp = 40.dp,
    /** Page edge inset; the cards carry their own inner padding. */
    val settingsPageHorizontal: Dp = 18.dp,
    /** One leading glyph tile on a settings row. */
    val settingsIconTile: Dp = 38.dp,
    val settingsIconGlyph: Dp = 19.dp,
    /** Info and action rows; taller than a field so a two-line subtitle breathes. */
    val settingsRowMinHeight: Dp = 60.dp,
    /** Input and dropdown triggers share this exact height. */
    val settingsFieldMinHeight: Dp = 52.dp,
    val settingsFieldMultilineMinHeight: Dp = 112.dp,
    val settingsFieldHorizontal: Dp = 14.dp,
    val settingsFieldLabelGap: Dp = 6.dp,
    val settingsChevron: Dp = 15.dp,
    val settingsCheckIcon: Dp = 16.dp,
    /** Trailing values (versions, model ids) never squeeze the row title flat. */
    val settingsValueMaxWidth: Dp = 190.dp,
    val settingsMenuRowMinHeight: Dp = 48.dp,
    /** A dropdown never covers more than this share of the usable viewport. */
    val settingsMenuMaxHeightFraction: Float = 0.6f,
    /** The round star badge in the root "current configuration" card. */
    val settingsConfigBadge: Dp = 44.dp,
    val settingsConfigMark: Dp = 22.dp,
    val settingsProgressTrack: Dp = 3.dp,
    /** Code panes: the full engine log and the shorter self-test report. */
    val settingsCodeMaxHeight: Dp = 460.dp,
    val settingsSelfTestMaxHeight: Dp = 220.dp,
    /** Hairline borders that are not the glass rim itself. */
    val hairline: Dp = 1.dp,
    val flatElevation: Dp = 0.dp,
    val menuShadowElevation: Dp = 10.dp,
    val menuItemIcon: Dp = 18.dp,
    val menuItemVerticalPadding: Dp = 9.dp,
)

/**
 * Spacing used by long lists, derived once from the user's 界面密度 choice.
 *
 * Kept as a composition local instead of sprinkling `if (compact)` through list rows:
 * the drawer, the transcript and any future list read the same resolved numbers, and
 * the setting only has to reach the root theme.
 */
@Immutable
data class ClaudroidDensity(
    val compact: Boolean = false,
    /** Gap between transcript messages; compact trades air for visible turns. */
    val chatMessageGap: Dp = if (compact) 20.dp else 32.dp,
    val drawerRowHeight: Dp = if (compact) 46.dp else 52.dp,
    /** Multiplier for list-row titles and timestamps; 1.0 keeps the base type scale. */
    val listFontScale: Float = if (compact) 0.92f else 1f,
)

/**
 * App-wide glass switch. `false` makes every new glass surface fall back to the
 * translucent-solid material; it also covers devices without RenderEffect.
 */
val LocalGlassEnabled = staticCompositionLocalOf { true }

/** Resolved list density from 设置 → 外观 → 界面密度. */
val LocalUiDensity = staticCompositionLocalOf { ClaudroidDensity() }

/**
 * Applies the density multiplier to a list-row style. Only the size changes: family,
 * weight and letter spacing stay so compact rows still read as the same UI.
 */
internal fun TextStyle.listScale(scale: Float): TextStyle =
    if (scale == 1f) {
        this
    } else {
        copy(
            fontSize = if (fontSize.isSpecified) fontSize * scale else fontSize,
            lineHeight = if (lineHeight.isSpecified) lineHeight * scale else lineHeight,
        )
    }

/**
 * Blur strength for every glass surface: 0 关、1 低、2 中、3 高.
 *
 * This is a composition local rather than a parameter on each call site so a change
 * in 设置 → 外观 recomposes the root theme and every already-visible pane updates
 * without recreating the screen or the activity.
 */
val LocalGlassBlurLevel = staticCompositionLocalOf { 2 }

/**
 * Global switch for the light tap feedback on custom controls. Settings → 触感反馈
 * flips it; individual OEMs may still suppress vibration when their own system
 * haptics setting is off, which is expected and not something the app overrides.
 */
val LocalHapticsEnabled = staticCompositionLocalOf { true }

internal val LocalClaudroidColors = staticCompositionLocalOf { LightClaudroidColors }
internal val LocalClaudroidShapes = staticCompositionLocalOf { ClaudroidShapes() }
internal val LocalClaudroidSpacing = staticCompositionLocalOf { ClaudroidSpacing() }
internal val LocalClaudroidSizes = staticCompositionLocalOf { ClaudroidSizes() }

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

    val sizes: ClaudroidSizes
        @Composable
        @ReadOnlyComposable
        get() = LocalClaudroidSizes.current
}
