package app.claudroid.ui.host

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import app.claudroid.remote.RemoteHostProfile
import app.claudroid.remote.RemotePhase
import app.claudroid.ui.components.pressFeedback
import app.claudroid.ui.components.quietClickable
import app.claudroid.ui.glass.GlassSurfaceStyle
import app.claudroid.ui.glass.glassSurface
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.AppType
import app.claudroid.ui.theme.ClaudroidTheme

/** The active remote host's dot; local engine readiness uses the same vocabulary. */
@Composable
internal fun hostPhaseColor(phase: RemotePhase): Color {
    val colors = ClaudroidTheme.colors
    return when (phase) {
        RemotePhase.ONLINE -> colors.success
        RemotePhase.CONNECTING -> colors.accent
        RemotePhase.ERROR -> colors.danger
        RemotePhase.OFFLINE -> colors.textTertiary
    }
}

/**
 * The execution target under the greeting: one chrome pill for the host, and, on a
 * remote host, a second pill naming the working directory.
 *
 * Each pill publishes its window bounds on every layout pass; the screen keeps those
 * rects and the pickers read them live. That keeps the panel attached when the IME
 * closes and the bar settles to a new position. The pills are siblings of the
 * captured page, never part of it, so the glass can sample the greeting behind them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostSelectionBar(
    host: RemoteHostProfile?,
    phase: RemotePhase,
    cwdLabel: String,
    onHostBounds: (Rect) -> Unit,
    onCwdBounds: (Rect) -> Unit,
    onChooseHost: () -> Unit,
    onChooseCwd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing

    FlowRow(
        modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.md),
        horizontalArrangement = Arrangement.spacedBy(
            space = spacing.xs,
            alignment = Alignment.CenterHorizontally,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        TargetPill(
            icon = if (host == null) AppIcons.Terminal else AppIcons.Plug,
            label = host?.name?.takeIf { it.isNotBlank() } ?: "本机",
            dotColor = if (host == null) colors.success else hostPhaseColor(phase),
            maxLabelWidth = sizes.hostCwdPillMaxWidth,
            onBounds = onHostBounds,
            onClick = onChooseHost,
        )
        if (host != null) {
            TargetPill(
                icon = AppIcons.Folder,
                label = cwdLabel,
                dotColor = null,
                maxLabelWidth = sizes.hostCwdPillMaxWidth,
                onBounds = onCwdBounds,
                onClick = onChooseCwd,
            )
        }
    }
}

@Composable
private fun TargetPill(
    icon: ImageVector,
    label: String,
    dotColor: Color?,
    maxLabelWidth: Dp,
    onBounds: (Rect) -> Unit,
    onClick: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing

    Row(
        Modifier
            // Window coordinates: the picker overlay is mounted at the screen root
            // and subtracts its own origin, exactly like the settings select row.
            .onGloballyPositioned { onBounds(it.boundsInWindow()) }
            .height(sizes.hostPillHeight)
            .pressFeedback(shape = shapes.fullShape)
            .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape)
            .quietClickable(onClick = onClick)
            .padding(horizontal = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(sizes.hostPillIcon),
        )
        Spacer(Modifier.width(spacing.xxs))
        Text(
            label,
            style = AppType.suggestionChip,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = maxLabelWidth),
        )
        if (dotColor != null) {
            Spacer(Modifier.width(spacing.xxs))
            Box(
                Modifier
                    .size(sizes.engineDot)
                    .clip(shapes.fullShape)
                    .background(dotColor)
            )
        }
    }
}
