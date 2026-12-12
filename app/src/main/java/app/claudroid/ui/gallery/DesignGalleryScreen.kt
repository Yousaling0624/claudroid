package app.claudroid.ui.gallery

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import app.claudroid.ui.components.ClaudeComposer
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.glass.GlassSurfaceStyle
import app.claudroid.ui.glass.LocalRootGlassBackdrop
import app.claudroid.ui.glass.claudroidBackground
import app.claudroid.ui.glass.glassSurface
import app.claudroid.ui.settings.components.SettingsCard
import app.claudroid.ui.settings.components.SettingsDropdown
import app.claudroid.ui.settings.components.SettingsInput
import app.claudroid.ui.settings.components.SettingsItem
import app.claudroid.ui.settings.components.SettingsNote
import app.claudroid.ui.settings.components.SettingsNoteTone
import app.claudroid.ui.settings.components.SettingsOption
import app.claudroid.ui.settings.components.SettingsScaffold
import app.claudroid.ui.settings.components.SettingsSection
import app.claudroid.ui.settings.components.settingsBorderColor
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.AppType
import app.claudroid.ui.theme.ClaudroidColors
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.DarkClaudroidColors
import app.claudroid.ui.theme.LightClaudroidColors
import app.claudroid.ui.theme.SettingsType
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * Debug-only visual reference for the design system.
 *
 * It exists to catch design drift by eye during development: every sample below
 * reads the same tokens as the product UI, and the gallery itself is checked by
 * the design-literal scanner. Reachable only from About in debug builds; release
 * builds never pass the callback.
 */
@Composable
fun DesignGalleryScreen(onBack: () -> Unit) {
    // Previews do not install an OnBackPressedDispatcherOwner.
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(onBack = onBack)
    }
    SettingsScaffold(
        title = "设计画廊",
        subtitle = "仅调试构建可见。所有样例都读取 ClaudroidTheme 令牌，不复制设计值。",
        backLabel = "返回关于",
        onBack = onBack,
    ) {
        ColorTokensSection()
        ShapeSpacingSection()
        SettingsComponentsSection()
        GlassStylesSection()
        ChromeSamplesSection()
    }
}

@Composable
private fun ColorTokensSection() {
    val spacing = ClaudroidTheme.spacing
    SettingsSection(
        "颜色令牌",
        "上排浅色、下排深色；色块直接读取令牌对象，标签只写角色名。",
    ) {
        TokenColorRow("浅色", LightClaudroidColors)
        Spacer(Modifier.height(spacing.sm))
        TokenColorRow("深色", DarkClaudroidColors)
    }
}

@Composable
private fun TokenColorRow(label: String, colors: ClaudroidColors) {
    val spacing = ClaudroidTheme.spacing
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val roles = listOf(
        "background" to colors.background,
        "surface" to colors.surface,
        "raised" to colors.surfaceRaised,
        "accent" to colors.accent,
        "accentSoft" to colors.accentSoft,
        "text1" to colors.textPrimary,
        "text2" to colors.textSecondary,
        "text3" to colors.textTertiary,
        "danger" to colors.danger,
        "success" to colors.success,
    )
    Column {
        Text(label, style = SettingsType.fieldLabel, color = ClaudroidTheme.colors.textTertiary)
        Spacer(Modifier.height(spacing.xs))
        roles.chunked(5).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                row.forEach { (name, color) ->
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(sizes.settingsConfigBadge)
                                .clip(shapes.smallShape)
                                .background(color)
                                .border(sizes.hairline, settingsBorderColor(), shapes.smallShape)
                        )
                        Spacer(Modifier.height(spacing.xxs))
                        Text(
                            name,
                            style = AppType.caption,
                            color = ClaudroidTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(spacing.xs))
        }
    }
}

@Composable
private fun ShapeSpacingSection() {
    val spacing = ClaudroidTheme.spacing
    val shapes = ClaudroidTheme.shapes
    SettingsSection("圆角与间距") {
        SettingsCard {
            Column(Modifier.fillMaxWidth().padding(vertical = spacing.sm)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ShapeSample("small", shapes.smallShape, shapes.small)
                    ShapeSample("medium", shapes.mediumShape, shapes.medium)
                    ShapeSample("large", shapes.largeShape, shapes.large)
                    ShapeSample("full", shapes.fullShape, null)
                }
                Spacer(Modifier.height(spacing.md))
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    SpacingSample("xxs", spacing.xxs)
                    SpacingSample("xs", spacing.xs)
                    SpacingSample("sm", spacing.sm)
                    SpacingSample("md", spacing.md)
                    SpacingSample("lg", spacing.lg)
                    SpacingSample("xl", spacing.xl)
                }
            }
        }
    }
}

@Composable
private fun ShapeSample(label: String, shape: Shape, radius: Dp?) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(sizes.settingsConfigBadge)
                .clip(shape)
                .background(colors.surfaceRaised)
                .border(sizes.hairline, settingsBorderColor(), shape)
        )
        Spacer(Modifier.height(spacing.xxs))
        Text(
            if (radius != null) "$label ${radius.value.toInt()}dp" else "$label 胶囊",
            style = AppType.caption,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun SpacingSample(label: String, value: Dp) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = AppType.caption,
            color = colors.textTertiary,
            modifier = Modifier.width(sizes.settingsConfigBadge),
        )
        Box(
            Modifier
                .height(sizes.engineDot)
                .width(value)
                .clip(shapes.fullShape)
                .background(colors.accent)
        )
        Spacer(Modifier.weight(1f))
        Text("${value.value.toInt()}dp", style = AppType.caption, color = colors.textTertiary)
    }
}

@Composable
private fun SettingsComponentsSection() {
    var input by remember { mutableStateOf("") }
    var choice by remember { mutableStateOf("auto") }
    val options = listOf(
        SettingsOption("auto", "自动（推荐）", "默认档位；没有交互宿主时由分类器决定"),
        SettingsOption("read", "只读", "允许读取与搜索"),
        SettingsOption("open", "完全放行", "仅在你信任模型时使用"),
    )
    SettingsSection("设置组件", "卡片、行、输入框与下拉都由公共组件渲染。") {
        SettingsCard {
            SettingsItem(
                title = "普通设置行",
                subtitle = "左侧图标块 + 标题/副标题 + 右侧 chevron",
                icon = AppIcons.Settings,
                onClick = {},
            )
            SettingsItem(
                title = "只读信息行",
                subtitle = "没有 onClick 时不带按钮语义",
                icon = AppIcons.Info,
                value = "示例值",
            )
            SettingsInput(
                label = "输入框",
                value = input,
                onValueChange = { input = it },
                placeholder = "输入示例",
                helper = "聚焦时边框使用 accent，错误时使用 danger。",
            )
            SettingsDropdown(
                label = "下拉选择",
                value = choice,
                options = options,
                onSelect = { choice = it },
                helper = "菜单由 SettingsScaffold 托管；空间不足时向上展开。",
            )
        }
    }
    SettingsSection("提示", "三种语气都使用同一套语义颜色。") {
        SettingsNote("中性提示：说明当前状态。")
        SettingsNote("成功提示：连接正常，可以继续。", tone = SettingsNoteTone.Success)
        SettingsNote("错误提示：检查网络后重试。", tone = SettingsNoteTone.Danger)
    }
}

@Composable
private fun GlassStylesSection() {
    val spacing = ClaudroidTheme.spacing
    val sizes = ClaudroidTheme.sizes
    val shapes = ClaudroidTheme.shapes
    val colors = ClaudroidTheme.colors
    SettingsSection(
        "玻璃三种样式",
        "Chrome 用于圆钮与胶囊，Panel 用于抽屉与大面板，Popup 用于菜单与对话框。",
    ) {
        GlassSpecimenHost {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                GlassSampleRow("Chrome") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChromeCircle(AppIcons.Menu)
                        ChromePill("Claude Sonnet")
                    }
                }
                GlassSampleRow("Panel") {
                    Box(
                        Modifier
                            .width(sizes.hostPickerWidth)
                            .height(sizes.settingsRowMinHeight)
                    ) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .glassSurface(GlassSurfaceStyle.Panel, shapes.mediumShape)
                                .padding(spacing.sm),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                "项目摘要",
                                style = SettingsType.rowTitle,
                                color = colors.textPrimary,
                            )
                            Text(
                                "面板用更实的 tint 保证长文本可读。",
                                style = SettingsType.rowSubtitle,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
                GlassSampleRow("Popup") {
                    Box(
                        Modifier
                            .width(sizes.titleMenuWidth)
                            .height(sizes.settingsMenuRowMinHeight)
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .glassSurface(GlassSurfaceStyle.Popup, shapes.smallShape)
                                .padding(horizontal = spacing.sm),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text("菜单项", style = SettingsType.value, color = colors.textPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassSampleRow(label: String, content: @Composable () -> Unit) {
    Column {
        Text(label, style = SettingsType.eyebrow, color = ClaudroidTheme.colors.textTertiary)
        Spacer(Modifier.height(ClaudroidTheme.spacing.xs))
        content()
    }
}

@Composable
private fun GlassSpecimenHost(content: @Composable BoxScope.() -> Unit) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val spacing = ClaudroidTheme.spacing
    val sizes = ClaudroidTheme.sizes
    val backdrop = rememberLayerBackdrop {
        drawRect(
            Brush.verticalGradient(
                listOf(colors.backgroundGradientTop, colors.backgroundGradientBottom)
            )
        )
        drawContent()
    }
    CompositionLocalProvider(LocalRootGlassBackdrop provides backdrop) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shapes.mediumShape)
                .claudroidBackground()
        ) {
            Box(Modifier.matchParentSize().layerBackdrop(backdrop)) {
                Column(
                    Modifier.fillMaxSize().padding(spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    repeat(3) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(sizes.settingsRowMinHeight)
                                .clip(shapes.smallShape)
                                .background(colors.surfaceRaised)
                        )
                    }
                }
            }
            Box(Modifier.padding(spacing.md)) { content() }
        }
    }
}

@Composable
private fun ChromeSamplesSection() {
    val spacing = ClaudroidTheme.spacing
    var value by remember { mutableStateOf("") }
    SettingsSection(
        "顶栏与 Composer（静态样例）",
        "真实页面把 chrome 作为采样层的 sibling 挂载；这里只演示材质与排版。",
    ) {
        GlassSpecimenHost { TopBarSample() }
        Spacer(Modifier.height(spacing.md))
        GlassSpecimenHost {
            ClaudeComposer(
                value = value,
                onValueChange = { value = it },
                placeholder = "输入消息…",
                running = false,
                onSend = {},
                onStop = {},
                onAttach = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TopBarSample() {
    val sizes = ClaudroidTheme.sizes
    val shapes = ClaudroidTheme.shapes
    val colors = ClaudroidTheme.colors
    Row(
        Modifier.fillMaxWidth().height(sizes.chromeButton),
        horizontalArrangement = Arrangement.spacedBy(sizes.topBarGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChromeCircle(AppIcons.Menu)
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape)
                    .padding(horizontal = sizes.titlePillHorizontalPadding),
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Claudroid", style = AppType.pillTitle, color = colors.textPrimary)
                Text("正在生成标题…", style = AppType.pillSubtitle, color = colors.textSecondary)
            }
        }
        ChromePill("Opus")
        ChromeCircle(AppIcons.Plus)
    }
}

@Composable
private fun ChromeCircle(icon: ImageVector) {
    val sizes = ClaudroidTheme.sizes
    val shapes = ClaudroidTheme.shapes
    val colors = ClaudroidTheme.colors
    Box(Modifier.size(sizes.chromeButton)) {
        Box(
            Modifier
                .fillMaxSize()
                .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(sizes.chromeIcon),
            )
        }
    }
}

@Composable
private fun ChromePill(label: String) {
    val sizes = ClaudroidTheme.sizes
    val shapes = ClaudroidTheme.shapes
    val colors = ClaudroidTheme.colors
    Box(Modifier.height(sizes.chromeButton)) {
        Box(
            Modifier
                .fillMaxHeight()
                .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape)
                .padding(horizontal = sizes.titlePillHorizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = AppType.pillTitle, color = colors.textPrimary)
        }
    }
}

@Preview(
    name = "设计画廊 · 浅色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "设计画廊 · 深色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DesignGalleryPreview() {
    GlassPreviewHost(width = null, height = null) {
        DesignGalleryScreen(onBack = {})
    }
}
