package app.claudroid.ui.theme

import android.app.Activity
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.claudroid.data.UiDensity

/**
 * The app's visual vocabulary: flat warm paper, one terracotta accent, hairline
 * borders instead of drop shadows, and a serif voice for the conversation.
 *
 * Material's scheme has no slot for paper tints, sand borders or a text-safe accent,
 * so those live in [AppColors]; everything else is mapped onto the M3 scheme so stock
 * components (menus, dialogs, switches) inherit the same palette.
 */
@Immutable
data class AppColors(
    /** Page background. Flat, no gradient. */
    val canvas: Color,
    /** Cards, composer, drawer surface. */
    val paper: Color,
    /** User bubbles, drawer selection, quiet fills. */
    val surface1: Color,
    /** Pressed states and disabled send button. */
    val surface2: Color,
    /** 1dp hairline borders. */
    val sand: Color,
    /** Primary text. */
    val ink: Color,
    /** Secondary text. */
    val graphite: Color,
    /** Tertiary text: timestamps, captions. */
    val stone: Color,
    /** Disabled-only text; never use for content. */
    val bone: Color,
    /** Decorative brand terracotta: marks, dots, filled buttons. */
    val orange: Color,
    val orangePressed: Color,
    /** Thin warm fill for thinking pills and notices. */
    val orangeSoft: Color,
    /** Text-safe terracotta for links and small labels. */
    val accentInk: Color,
    val codeBg: Color,
    val codeFg: Color,
    val error: Color,
    val success: Color,
    val dark: Boolean,
)

private val LightAppColors = AppColors(
    canvas = Color(0xFFF8F4ED),
    paper = Color(0xFFFBF9F4),
    surface1 = Color(0xFFF0EAE0),
    surface2 = Color(0xFFE8E0D2),
    sand = Color(0xFFDDD2BD),
    ink = Color(0xFF2D2520),
    graphite = Color(0xFF5A4F44),
    stone = Color(0xFF74695E),
    bone = Color(0xFFB5AB9E),
    orange = Color(0xFFD97757),
    orangePressed = Color(0xFFBE6242),
    orangeSoft = Color(0xFFF2DDD0),
    accentInk = Color(0xFFA64C2F),
    codeBg = Color(0xFF1F1B16),
    codeFg = Color(0xFFE8E0D2),
    error = Color(0xFFA8412F),
    success = Color(0xFF5F8F53),
    dark = false,
)

private val DarkAppColors = AppColors(
    canvas = Color(0xFF1C1B1A),
    paper = Color(0xFF2C2C2A),
    surface1 = Color(0xFF2C2C2A),
    surface2 = Color(0xFF3A3936),
    sand = Color(0xFF45443F),
    ink = Color(0xFFF5F4EF),
    graphite = Color(0xFFC3C2B7),
    stone = Color(0xFF97958A),
    bone = Color(0xFF6A675F),
    orange = Color(0xFFD97757),
    orangePressed = Color(0xFFE08A6D),
    orangeSoft = Color(0xFF4A352A),
    accentInk = Color(0xFFE89577),
    codeBg = Color(0xFF14130F),
    codeFg = Color(0xFFE8E0D2),
    error = Color(0xFFE9A08F),
    success = Color(0xFF8FBF83),
    dark = true,
)

private val LocalAppColors = staticCompositionLocalOf { LightAppColors }

/** Tail of the Material theme: colors the scheme has no slot for. */
val MaterialTheme.appColors: AppColors
    @Composable
    @ReadOnlyComposable
    get() = LocalAppColors.current

private val Light = lightColorScheme(
    primary = LightAppColors.orange,
    onPrimary = Color(0xFFFFFBF7),
    primaryContainer = LightAppColors.orangeSoft,
    onPrimaryContainer = Color(0xFF4E2414),
    secondary = LightAppColors.graphite,
    onSecondary = Color(0xFFFFFBF7),
    secondaryContainer = LightAppColors.surface1,
    onSecondaryContainer = LightAppColors.ink,
    tertiary = LightAppColors.accentInk,
    onTertiary = Color(0xFFFFFBF7),
    background = LightAppColors.canvas,
    onBackground = LightAppColors.ink,
    surface = LightAppColors.paper,
    onSurface = LightAppColors.ink,
    surfaceVariant = LightAppColors.surface1,
    onSurfaceVariant = LightAppColors.graphite,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = LightAppColors.paper,
    surfaceContainerLow = LightAppColors.paper,
    surfaceContainer = LightAppColors.surface1,
    surfaceContainerHigh = LightAppColors.surface2,
    surfaceContainerHighest = LightAppColors.surface2,
    outline = LightAppColors.sand,
    outlineVariant = LightAppColors.sand,
    error = LightAppColors.error,
    onError = Color(0xFFFFF8F4),
    errorContainer = Color(0xFFF6DED7),
    onErrorContainer = Color(0xFF47130A),
    inverseSurface = LightAppColors.ink,
    inverseOnSurface = LightAppColors.paper,
    inversePrimary = Color(0xFFE89577),
)

private val Dark = darkColorScheme(
    primary = DarkAppColors.orange,
    onPrimary = Color(0xFF2A1209),
    primaryContainer = DarkAppColors.orangeSoft,
    onPrimaryContainer = Color(0xFFF8DDD2),
    secondary = DarkAppColors.graphite,
    onSecondary = Color(0xFF22211F),
    secondaryContainer = DarkAppColors.surface2,
    onSecondaryContainer = DarkAppColors.ink,
    tertiary = DarkAppColors.accentInk,
    onTertiary = Color(0xFF2A1209),
    background = DarkAppColors.canvas,
    onBackground = DarkAppColors.ink,
    surface = DarkAppColors.paper,
    onSurface = DarkAppColors.ink,
    surfaceVariant = DarkAppColors.surface2,
    onSurfaceVariant = DarkAppColors.graphite,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF1A1918),
    surfaceContainerLow = Color(0xFF242422),
    surfaceContainer = DarkAppColors.surface1,
    surfaceContainerHigh = DarkAppColors.surface2,
    surfaceContainerHighest = Color(0xFF45443F),
    outline = DarkAppColors.sand,
    outlineVariant = DarkAppColors.sand,
    error = DarkAppColors.error,
    onError = Color(0xFF2A0D06),
    errorContainer = Color(0xFF5C2116),
    onErrorContainer = Color(0xFFFFDAD1),
    inverseSurface = DarkAppColors.ink,
    inverseOnSurface = DarkAppColors.canvas,
    inversePrimary = Color(0xFFA64C2F),
)

/** Serif for the assistant voice and greetings; system CJK falls back to Noto Serif. */
val DisplayFamily = FontFamily.Serif
val SansFamily = FontFamily.SansSerif
val MonoFamily = FontFamily.Monospace

// includeFontPadding = false tightens the vertical rhythm; Android's default font
// padding makes serif headings sit visibly low inside their line box.
internal fun base(
    size: Float,
    lineHeight: Float,
    weight: FontWeight = FontWeight.Normal,
    family: FontFamily? = null,
    letterSpacing: Float = 0f,
) = TextStyle(
    fontFamily = family,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = letterSpacing.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/**
 * Typography for the transcript. Kept out of Material's [Typography] so the settings
 * and workspace screens do not accidentally become serif.
 */
object AppType {
    val greeting = base(32f, 38f, family = DisplayFamily, letterSpacing = -0.4f)
    val assistantBody = base(16f, 25f, family = DisplayFamily)
    val assistantHeadingLarge = base(24f, 31f, family = DisplayFamily, letterSpacing = -0.2f)
    val assistantHeading = base(20f, 26f, family = DisplayFamily)
    val assistantHeadingSmall = base(17f, 23f, family = DisplayFamily, weight = FontWeight.Medium)
    val assistantHeadingTiny = base(16f, 22f, family = DisplayFamily, weight = FontWeight.Medium)
    val userBody = base(16f, 24f, family = SansFamily)
    val caption = base(11f, 14f, family = SansFamily)
    val captionMedium = base(11f, 14f, family = SansFamily, weight = FontWeight.Medium)
    /** Slightly larger than [caption] for queued lines and the edit banner. */
    val captionTight = base(11.5f, 16f, family = SansFamily)
    val footnote = base(10.5f, 14f, family = SansFamily)
    val hint = base(12.5f, 18f, family = SansFamily)
    /** Landing subtitle under the serif greeting. */
    val homeSubtitle = base(14f, 21f, family = SansFamily)
    /** Floating top bar: the session title and its running sub-line. */
    val pillTitle = base(15f, 20f, family = SansFamily, weight = FontWeight.SemiBold, letterSpacing = -0.1f)
    val pillSubtitle = base(10.5f, 13f, family = SansFamily)
    /** Full model name inside the top-bar pill; middle-ellipsised when it cannot fit. */
    val modelPill = base(12.5f, 18f, family = SansFamily, weight = FontWeight.Medium)
    /** Suggestion chips under the greeting, one quiet line each. */
    val suggestionChip = base(12.5f, 18f, family = SansFamily, weight = FontWeight.Medium)
    /** Full model name at the top of the model menu. */
    val menuHeader = base(13f, 18f, family = SansFamily, weight = FontWeight.SemiBold, letterSpacing = -0.1f)
    /** Action rows in the floating menus. */
    val menuItem = base(14f, 20f, family = SansFamily)
    /** Queue count above the queued rows. */
    val queueCount = base(11f, 14f, family = SansFamily)
    val code = base(14f, 21f, family = MonoFamily)
}

/**
 * Settings-only type scale. The page title and section headings are deliberately
 * larger and tighter than the M3 title slots: settings pages are scanned, not read,
 * so the hierarchy has to survive a glance. Kept out of [AppTypography] so dialogs,
 * menus and the transcript do not grow with it.
 */
object SettingsType {
    /** Page H1 under the floating bar. */
    val h1 = base(26f, 33f, family = SansFamily, weight = FontWeight.SemiBold, letterSpacing = -0.6f)
    /** Section H2 above each paper card. */
    val h2 = base(17.5f, 23f, family = SansFamily, weight = FontWeight.SemiBold, letterSpacing = -0.25f)
    /** All-caps-ish group label / eyebrow; CJK still reads as a quiet caption. */
    val eyebrow = base(10.5f, 14f, family = SansFamily, weight = FontWeight.Medium, letterSpacing = 1.15f)
    /** Supporting sentence under H1 and H2. */
    val intro = base(13.5f, 20f, family = SansFamily)
    /** Row and option titles: heavier than M3 titleMedium, still compact. */
    val rowTitle = base(17f, 23f, family = SansFamily, weight = FontWeight.SemiBold, letterSpacing = -0.1f)
    /** Field label above an input or a dropdown trigger. */
    val fieldLabel = base(12f, 16f, family = SansFamily, weight = FontWeight.Medium)
    /** Row subtitles, helper copy and validation messages. */
    val rowSubtitle = base(13f, 18f, family = SansFamily)
    /** The current value inside a field, dropdown trigger or trailing slot. */
    val value = base(14f, 20f, family = SansFamily)
    /** Root hero headline. */
    val hero = base(19f, 25f, family = SansFamily, weight = FontWeight.SemiBold, letterSpacing = -0.25f)
}

private val AppTypography = Typography(
    displaySmall = AppType.greeting,
    headlineMedium = base(24f, 31f, family = DisplayFamily, letterSpacing = -0.2f),
    headlineSmall = base(20f, 26f, family = DisplayFamily),
    titleLarge = base(17f, 24f, family = SansFamily, weight = FontWeight.SemiBold, letterSpacing = -0.1f),
    titleMedium = base(15f, 20f, family = SansFamily, weight = FontWeight.Medium),
    titleSmall = base(13f, 18f, family = SansFamily, weight = FontWeight.Medium),
    bodyLarge = AppType.userBody,
    bodyMedium = base(14f, 21f, family = SansFamily),
    bodySmall = base(12.5f, 18f, family = SansFamily),
    labelLarge = base(14f, 18f, family = SansFamily, weight = FontWeight.Medium),
    labelMedium = base(12f, 16f, family = SansFamily, weight = FontWeight.Medium),
    labelSmall = AppType.captionMedium,
)

/**
 * One rounded-corner scale for the whole app. Cards, fields, chips, sheets and dialogs
 * all read from here so a later refinement is a one-line change instead of a hunt for
 * scattered `RoundedCornerShape(...)` literals. The steps are intentionally close:
 * paper should feel softly pressed, not pill-shaped everywhere.
 */
object Radii {
    val xs: Dp = 12.dp
    val sm: Dp = 16.dp
    val md: Dp = 20.dp
    /** Floating dropdown menus sit between md and lg so they read lighter than sheets. */
    val menu: Dp = 22.dp
    val lg: Dp = 24.dp
    val xl: Dp = 28.dp
    val xxl: Dp = 32.dp

    fun shape(size: Dp) = RoundedCornerShape(size)
    val xsShape get() = shape(xs)
    val smShape get() = shape(sm)
    val mdShape get() = shape(md)
    val menuShape get() = shape(menu)
    val lgShape get() = shape(lg)
    val xlShape get() = shape(xl)
    val xxlShape get() = shape(xxl)
}

/** Mapped onto the M3 shape scale so stock components inherit the same softness. */
private val AppShapes = Shapes(
    extraSmall = Radii.xsShape,
    small = Radii.smShape,
    medium = Radii.mdShape,
    large = Radii.lgShape,
    extraLarge = Radii.xxlShape,
)

/** Page rhythm shared by every screen. */
object Spacing {
    val page = 20.dp
    val gap = 12.dp
    val section = 20.dp
}

/**
 * Android's "remove animations" accessibility setting. Motion helpers read this so a
 * user who asks for a calmer UI gets instant state changes instead of springs/fades.
 */
val LocalReduceMotion = compositionLocalOf { false }

@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

@Composable
fun ClaudroidTheme(
    themeMode: Int = 0,
    glassEnabled: Boolean = true,
    glassBlurLevel: Int = 2,
    hapticsEnabled: Boolean = true,
    uiDensity: UiDensity = UiDensity.STANDARD,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val colors = if (dark) Dark else Light
    val appColors = if (dark) DarkAppColors else LightAppColors
    val claudroidColors = if (dark) DarkClaudroidColors else LightClaudroidColors
    val shapes = remember { ClaudroidShapes() }
    val spacing = remember { ClaudroidSpacing() }
    val sizes = remember { ClaudroidSizes() }
    val density = remember(uiDensity) { ClaudroidDensity(compact = uiDensity == UiDensity.COMPACT) }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalAppColors provides appColors,
        LocalClaudroidColors provides claudroidColors,
        LocalClaudroidShapes provides shapes,
        LocalClaudroidSpacing provides spacing,
        LocalClaudroidSizes provides sizes,
        LocalGlassEnabled provides glassEnabled,
        LocalGlassBlurLevel provides glassBlurLevel.coerceIn(0, 3),
        LocalHapticsEnabled provides hapticsEnabled,
        LocalUiDensity provides density,
        LocalReduceMotion provides rememberReduceMotion(),
    ) {
        MaterialTheme(colorScheme = colors, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
