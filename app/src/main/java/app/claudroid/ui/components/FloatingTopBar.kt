package app.claudroid.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.glass.GlassSurfaceStyle
import app.claudroid.ui.glass.glassSurface
import app.claudroid.ui.text.MiddleEllipsisText
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.AppType
import app.claudroid.ui.theme.ClaudroidSizes
import app.claudroid.ui.theme.ClaudroidTheme
import androidx.compose.ui.tooling.preview.Preview
import android.content.res.Configuration

/** Height of the floating bar itself, excluding the status-bar inset. */
val FloatingTopBarHeight: Dp = ClaudroidSizes().topBarHeight

/** The two dropdowns share one width budget so they read as the same family. */
val TitleMenuWidth: Dp = ClaudroidSizes().titleMenuWidth
val ModelMenuWidth: Dp = ClaudroidSizes().modelMenuWidth

/**
 * Four detached glass capsules instead of a full-width app bar: a round drawer
 * button, the long title pill, the model switcher and a round new-chat button.
 *
 * Each pill is a real glass pane (`glassSurface` + the root page backdrop) rather
 * than a paper sticker: the content under the bar blurs and refracts through it, and
 * the gaps between the pills stay open so the page remains visible. The bar is a
 * sibling of each screen's captured content, never inside it.
 *
 * Both pills own a downward dropdown anchored to their own bounds. The slots receive
 * the already-computed offset so the screens only declare menu content; title menus
 * centre under the pill (negative offsets are allowed when the pill is narrower than
 * the menu) and model menus right-align to it. M3's popup position provider clamps
 * both to the window.
 */
@Composable
fun FloatingTopBar(
    title: String,
    subtitle: String?,
    modelLabel: String,
    running: Boolean,
    onOpenDrawer: () -> Unit,
    onModelClick: () -> Unit,
    onNewChat: () -> Unit,
    modifier: Modifier = Modifier,
    titleMenuOpen: Boolean = false,
    modelMenuOpen: Boolean = false,
    onTitleClick: (() -> Unit)? = null,
    titleMenu: (@Composable (DpOffset) -> Unit)? = null,
    modelMenu: (@Composable (DpOffset) -> Unit)? = null,
) {
    val sizes = ClaudroidTheme.sizes
    val density = LocalDensity.current
    // The model pill is content-sized, so its measured width (not the row's remaining
    // maxWidth) is what right-aligns the dropdown to the pill's trailing edge.
    var modelPillWidth by remember { mutableStateOf(sizes.zero) }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(
                horizontal = sizes.topBarHorizontalPadding,
                vertical = sizes.topBarVerticalPadding,
            )
    ) {
        // A long mapped model id must not starve the title: the model pill may grow to
        // its token cap, but never past this share of the bar.
        val modelCap = minOf(sizes.modelPillMaxWidth, maxWidth * 0.40f)
        Row(
            Modifier
                .fillMaxWidth()
                .height(sizes.chromeButton),
            horizontalArrangement = Arrangement.spacedBy(sizes.topBarGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopBarButton(
                icon = AppIcons.Menu,
                label = "会话记录",
                onClick = onOpenDrawer,
            )

            BoxWithConstraints(Modifier.weight(1f)) {
                TitlePill(
                    title = title,
                    subtitle = subtitle,
                    running = running,
                    hasMenu = titleMenu != null,
                    menuOpen = titleMenuOpen,
                    onClick = onTitleClick,
                )
                titleMenu?.invoke(
                    DpOffset(
                        // Negative when the title pill is narrower than the menu: the
                        // menu still centres under the pill, and M3's popup position
                        // provider keeps it inside the window.
                        (maxWidth - TitleMenuWidth) / 2,
                        sizes.titleMenuVerticalOffset,
                    )
                )
            }

            BoxWithConstraints(
                modifier = Modifier
                    .height(sizes.chromeButton)
                    .onSizeChanged { modelPillWidth = with(density) { it.width.toDp() } },
                contentAlignment = Alignment.CenterEnd,
            ) {
                ModelPill(
                    label = modelLabel,
                    menuOpen = modelMenuOpen,
                    maxWidth = modelCap,
                    onClick = onModelClick,
                )
                modelMenu?.invoke(
                    DpOffset(
                        (modelPillWidth - ModelMenuWidth).coerceAtMost(sizes.zero),
                        sizes.titleMenuVerticalOffset,
                    )
                )
            }

            TopBarButton(
                icon = AppIcons.Plus,
                label = "新对话",
                onClick = onNewChat,
            )
        }
    }
}

/**
 * Round chrome button with a 44dp target; every bar and composer control uses the
 * same silhouette so a press feels like the same object across the screen.
 */
@Composable
private fun TopBarButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    // The wrapper owns the 44dp touch target; the glass fills it, so the round
    // silhouette and its hit area cannot drift apart.
    Box(Modifier.size(sizes.chromeButton)) {
        Box(
            Modifier
                .fillMaxSize()
                .pressFeedback(shape = shapes.fullShape, dragMorph = true)
                .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape)
                .quietClickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = colors.textSecondary,
                modifier = Modifier.size(sizes.chromeIcon),
            )
        }
    }
}

/**
 * Shared dropdown chrome for the title and model menus: the Popup glass material,
 * medium corners and no tonal wash. The default M3 menu surface reads too cool and too
 * square next to the floating capsules, and a solid surface with a 70%-white border
 * (the old dark look) read as a hard white frame.
 *
 * The menu is a separate popup window, so it cannot sample the activity's page layer;
 * [glassSurface] is forced to its static material, which keeps the same 1dp rim, top
 * sheen and translucency as the in-window Popup menus.
 */
@Composable
fun FloatingMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    width: Dp,
    offset: DpOffset,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier
            .width(width)
            .glassSurface(GlassSurfaceStyle.Popup, shapes.mediumShape, forceFallback = true),
        offset = offset,
        shape = shapes.mediumShape,
        containerColor = Color.Transparent,
        tonalElevation = sizes.flatElevation,
        shadowElevation = sizes.flatElevation,
        border = null,
        content = content,
    )
}

/** One icon + label row in a [FloatingMenu], with disabled colors from the M3 menu. */
@Composable
fun FloatingMenuItem(
    text: String,
    icon: ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val spacing = ClaudroidTheme.spacing
    val sizes = ClaudroidTheme.sizes
    DropdownMenuItem(
        text = {
            Text(text, style = AppType.menuItem)
        },
        leadingIcon = {
            Icon(icon, contentDescription = null, modifier = Modifier.size(sizes.menuItemIcon))
        },
        onClick = onClick,
        enabled = enabled,
        colors = MenuDefaults.itemColors(
            textColor = colors.textPrimary,
            leadingIconColor = colors.textSecondary,
            disabledTextColor = colors.textTertiary,
            disabledLeadingIconColor = colors.textTertiary,
        ),
        contentPadding = PaddingValues(
            horizontal = spacing.md,
            vertical = sizes.menuItemVerticalPadding,
        ),
    )
}

@Composable
private fun TitlePill(
    title: String,
    subtitle: String?,
    running: Boolean,
    hasMenu: Boolean,
    menuOpen: Boolean,
    onClick: (() -> Unit)?,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    Row(
        Modifier
            .fillMaxSize()
            .pressFeedback(enabled = hasMenu, shape = shapes.fullShape, dragMorph = true)
            .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape)
            .quietClickable(enabled = hasMenu) { onClick?.invoke() }
            .padding(horizontal = sizes.titlePillHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppType.pillTitle,
                color = colors.textPrimary,
            )
            AnimatedVisibility(
                visible = running && subtitle != null,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TypingDots(dotSize = sizes.titleDot, color = colors.accent)
                    Spacer(Modifier.width(spacing.xxs))
                    Text(
                        subtitle.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AppType.pillSubtitle,
                        color = colors.textTertiary,
                    )
                }
            }
        }
        if (hasMenu) {
            Spacer(Modifier.width(spacing.xxs))
            RotatingChevron(
                expanded = menuOpen,
                tint = colors.textTertiary,
                size = sizes.titleChevron,
            )
        }
    }
}

@Composable
private fun ModelPill(
    label: String,
    menuOpen: Boolean,
    maxWidth: Dp,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    // The wrapper fixes the pill's height and max width; the glass fills it so the
    // pill lines up with the 44dp round buttons beside it.
    Box(
        Modifier
            .height(sizes.chromeButton)
            .widthIn(max = maxWidth)
    ) {
        Row(
            Modifier
                .fillMaxHeight()
                .pressFeedback(shape = shapes.fullShape, dragMorph = true)
                .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape)
                .quietClickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                }
                .padding(horizontal = sizes.modelPillHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ClaudeMark(size = sizes.modelPillMark, color = colors.accent)
            Spacer(Modifier.width(spacing.xxs))
            MiddleEllipsisText(
                text = label,
                style = AppType.modelPill,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(spacing.xxs))
            RotatingChevron(
                expanded = menuOpen,
                tint = colors.textTertiary,
                size = sizes.modelPillChevron,
            )
        }
    }
}

@Preview(
    name = "顶栏 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "顶栏 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun FloatingTopBarPreview() {
    GlassPreviewHost {
        Box(Modifier.fillMaxSize()) {
            FloatingTopBar(
                title = "Claudroid",
                subtitle = "正在生成标题…",
                modelLabel = "Opus · claude-opus-4-5-20251101",
                running = true,
                onOpenDrawer = {},
                onModelClick = {},
                onNewChat = {},
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}
