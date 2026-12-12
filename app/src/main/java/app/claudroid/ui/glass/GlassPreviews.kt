package app.claudroid.ui.glass

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val PreviewWidth = 360.dp
private val PreviewHeight = 520.dp
private val PreviewChromeSize = 46.dp
private val PreviewChromeIcon = 20.dp
private val PreviewPanelWidth = 300.dp
private val PreviewDrawerWidth = 280.dp
private val PreviewMenuWidth = 248.dp
private val PreviewDialogWidth = 320.dp

/**
 * Preview host that actually captures a sample page, so `glassSurface` can sample
 * blur/refraction instead of always showing the no-backdrop fallback.
 *
 * Previews run [ClaudroidTheme] with `themeMode = 0`; pair the host with an explicit
 * `uiMode = UI_MODE_NIGHT_YES` annotation for the dark specimen.
 */
@Composable
fun GlassPreviewHost(
    enabled: Boolean = true,
    themeMode: Int = 0,
    width: Dp? = PreviewWidth,
    height: Dp? = PreviewHeight,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    ClaudroidTheme(themeMode = themeMode, glassEnabled = enabled) {
        val colors = ClaudroidTheme.colors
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
                modifier
                    .then(
                        if (width != null && height != null) {
                            Modifier.size(width, height)
                        } else {
                            Modifier.fillMaxSize()
                        }
                    )
                    .claudroidBackground()
            ) {
                Box(Modifier.matchParentSize().layerBackdrop(backdrop)) {
                    PreviewSamplePage()
                }
                content()
            }
        }
    }
}

@Composable
private fun PreviewSamplePage() {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val spacing = ClaudroidTheme.spacing
    Column(
        Modifier.fillMaxSize().padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Text(
            "Claudroid",
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
        )
        Text(
            "暖纸、陶土与一层薄玻璃。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            repeat(2) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(64.dp)
                        .clip(shapes.smallShape)
                        .background(colors.surface)
                )
            }
        }
        Text(
            "玻璃后方的文字应有轻微模糊与边缘折射，但必须保持可读；深色里边框只是一条细白线，不发光。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun ChromeButton(icon: ImageVector) {
    Box(
        Modifier
            .size(PreviewChromeSize)
            .glassSurface(GlassSurfaceStyle.Chrome, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = ClaudroidTheme.colors.textPrimary,
            modifier = Modifier.size(PreviewChromeIcon),
        )
    }
}

@Composable
private fun ChromeChip(label: String) {
    Box(
        Modifier
            .height(PreviewChromeSize)
            .glassSurface(GlassSurfaceStyle.Chrome, CircleShape)
            .padding(horizontal = ClaudroidTheme.spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = ClaudroidTheme.colors.textPrimary,
        )
    }
}

@Preview(
    name = "Chrome · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "Chrome · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ChromeGlassPreview() {
    GlassPreviewHost {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ClaudroidTheme.spacing.md),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(ClaudroidTheme.spacing.sm)) {
                    ChromeButton(AppIcons.Menu)
                    ChromeButton(AppIcons.Plus)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(ClaudroidTheme.spacing.sm)) {
                    ChromeChip("Claude Sonnet 4.5")
                    ChromeChip("自动")
                }
            }
        }
    }
}

@Preview(
    name = "Panel 卡片 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "Panel 卡片 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun PanelCardGlassPreview() {
    GlassPreviewHost {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .width(PreviewPanelWidth)
                    .glassSurface(GlassSurfaceStyle.Panel, ClaudroidTheme.shapes.mediumShape)
                    .padding(ClaudroidTheme.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(ClaudroidTheme.spacing.sm),
            ) {
                Text(
                    "项目摘要",
                    style = MaterialTheme.typography.titleLarge,
                    color = ClaudroidTheme.colors.textPrimary,
                )
                Text(
                    "面板用更实的暖纸 tint 保证长文本可读，折射只发生在边缘。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClaudroidTheme.colors.textSecondary,
                )
            }
        }
    }
}

@Preview(
    name = "Panel 抽屉面 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "Panel 抽屉面 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun PanelDrawerGlassPreview() {
    GlassPreviewHost {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            val shape = RoundedCornerShape(
                topEnd = ClaudroidTheme.shapes.large,
                bottomEnd = ClaudroidTheme.shapes.large,
            )
            Column(
                Modifier
                    .fillMaxHeight()
                    .width(PreviewDrawerWidth)
                    .glassSurface(GlassSurfaceStyle.Panel, shape)
                    .padding(ClaudroidTheme.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(ClaudroidTheme.spacing.md),
            ) {
                Text(
                    "会话记录",
                    style = MaterialTheme.typography.titleLarge,
                    color = ClaudroidTheme.colors.textPrimary,
                )
                repeat(4) { index ->
                    Text(
                        "暖纸色玻璃的层次 ${index + 1}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClaudroidTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Preview(
    name = "Popup 菜单 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "Popup 菜单 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun PopupMenuGlassPreview() {
    GlassPreviewHost {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .width(PreviewMenuWidth)
                    .glassSurface(GlassSurfaceStyle.Popup, ClaudroidTheme.shapes.mediumShape)
                    .padding(vertical = ClaudroidTheme.spacing.xs),
            ) {
                MenuRow("Claude Sonnet 4.5", selected = true)
                MenuRow("Claude Haiku 4")
                MenuRow("当前档位", selected = false)
            }
        }
    }
}

@Composable
private fun MenuRow(label: String, selected: Boolean = false) {
    val colors = ClaudroidTheme.colors
    val row = if (selected) {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ClaudroidTheme.spacing.xs)
            .clip(ClaudroidTheme.shapes.smallShape)
            .background(colors.surfaceRaised)
    } else {
        Modifier.fillMaxWidth()
    }
    Box(
        row.padding(
            horizontal = ClaudroidTheme.spacing.sm,
            vertical = ClaudroidTheme.spacing.sm,
        )
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) colors.textPrimary else colors.textSecondary,
        )
    }
}

@Preview(
    name = "Popup 对话框 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "Popup 对话框 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun PopupDialogGlassPreview() {
    GlassPreviewHost {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .width(PreviewDialogWidth)
                    .glassSurface(GlassSurfaceStyle.Popup, ClaudroidTheme.shapes.largeShape)
                    .padding(ClaudroidTheme.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(ClaudroidTheme.spacing.md),
            ) {
                Text(
                    "重命名会话",
                    style = MaterialTheme.typography.titleLarge,
                    color = ClaudroidTheme.colors.textPrimary,
                )
                Text(
                    "给这段对话一个便于回忆的名字。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClaudroidTheme.colors.textSecondary,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(
                        ClaudroidTheme.spacing.md,
                        Alignment.End,
                    ),
                ) {
                    Text(
                        "取消",
                        style = MaterialTheme.typography.labelLarge,
                        color = ClaudroidTheme.colors.textSecondary,
                    )
                    Text(
                        "保存",
                        style = MaterialTheme.typography.labelLarge,
                        color = ClaudroidTheme.colors.accent,
                    )
                }
            }
        }
    }
}
