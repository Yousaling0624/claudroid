package app.claudroid.ui.host

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.claudroid.remote.RemoteHostsState
import app.claudroid.remote.RemotePhase
import app.claudroid.ui.components.Motion
import app.claudroid.ui.components.pressFeedback
import app.claudroid.ui.components.quietClickable
import app.claudroid.ui.glass.GlassSurfaceStyle
import app.claudroid.ui.glass.glassSurface
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.LocalReduceMotion
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The host switcher, mounted in the screen root rather than a Dialog or a Popup.
 *
 * Glass samples the page backdrop, and a separate window cannot see that backdrop.
 * The panel is placed from the pill's window bounds: it prefers to open upwards
 * (the pill sits just above the composer), falls back downwards, and is clamped to
 * the safe drawing area. The surface is the regular Popup glass; the rows stay solid.
 */
@Composable
fun HostPickerPanel(
    anchor: Rect?,
    hosts: RemoteHostsState,
    currentHostId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
    onManageHosts: (() -> Unit)? = null,
) {
    val colors = ClaudroidTheme.colors
    val spacing = ClaudroidTheme.spacing

    AnchoredPickerPanel(anchor = anchor, onDismiss = onDismiss) {
        Text(
            "在哪儿执行？",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            modifier = Modifier.padding(
                start = spacing.sm,
                end = spacing.sm,
                top = spacing.xs,
                bottom = spacing.xxs,
            ),
        )
        Column(
            Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            HostChoiceRow(
                title = "本机",
                subtitle = "在手机里通过 PRoot 运行",
                selected = normalizeHostId(currentHostId) == null,
                dotColor = colors.success,
                onClick = { onSelect(null) },
            )
            hosts.hosts.forEach { host ->
                val phase = hosts.runtime[host.id]?.phase ?: RemotePhase.OFFLINE
                HostChoiceRow(
                    title = host.name.ifBlank { host.baseUrl },
                    subtitle = "${remotePhaseLabel(phase)} · ${host.baseUrl}",
                    selected = sameHost(currentHostId, host.id),
                    dotColor = hostPhaseColor(phase),
                    onClick = { onSelect(host.id) },
                )
            }
            if (hosts.hosts.isEmpty()) {
                Text(
                    "还没有配对的主机。当前只在本机执行。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                )
            }
        }
        // Pairing lives in Settings, so the switcher keeps a deep link instead of
        // duplicating the form. Two half-width actions keep the panel height unchanged.
        Row(Modifier.fillMaxWidth()) {
            if (onManageHosts != null) {
                PickerFooterAction(
                    label = "管理主机",
                    onClick = onManageHosts,
                    modifier = Modifier.weight(1f),
                    accent = true,
                )
            }
            PickerFooterAction(
                label = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HostChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    dotColor: Color,
    onClick: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.xs)
            .heightIn(min = sizes.pickerRowMinHeight)
            .clip(shapes.mediumShape)
            .background(
                if (selected) colors.surfaceRaised else colors.surfaceRaised.copy(alpha = 0f)
            )
            .pressFeedback(shape = shapes.mediumShape)
            .quietClickable(onClick = onClick)
            .padding(horizontal = spacing.sm, vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(sizes.engineDot)
                .clip(shapes.fullShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(spacing.xs))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Spacer(Modifier.width(spacing.xs))
            Icon(
                AppIcons.Check,
                contentDescription = "当前主机",
                tint = colors.accent,
                modifier = Modifier.size(sizes.menuItemIcon),
            )
        }
    }
}

/**
 * A compact, self-measuring glass panel anchored to a chrome pill.
 *
 * Kept in the same composition window as the page: Dialog, Popup and
 * ModalBottomSheet each create a new window, where the backdrop cannot be sampled.
 * Entry is a short fade + scale from the anchor; dismissal is immediate so a tap
 * never waits on an exit animation.
 */
@Composable
internal fun AnchoredPickerPanel(
    anchor: Rect?,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    var panelSize by remember { mutableStateOf(IntSize.Zero) }

    BackHandler { onDismiss() }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBounds = it.boundsInWindow() }
    ) {
        val viewportWidth = constraints.maxWidth.toFloat()
        val viewportHeight = constraints.maxHeight.toFloat()
        val marginPx = with(density) { spacing.sm.toPx() }
        val gapPx = with(density) { sizes.pickerAnchorGap.toPx() }
        val safe = WindowInsets.safeDrawing.asPaddingValues()
        val topInsetPx = with(density) { safe.calculateTopPadding().toPx() }
        val bottomInsetPx = with(density) { safe.calculateBottomPadding().toPx() }

        val panelWidthPx = min(
            with(density) { sizes.hostPickerWidth.toPx() },
            (viewportWidth - marginPx * 2f).coerceAtLeast(0f),
        )
        val maxPanelHeightPx = (
            (viewportHeight - topInsetPx - bottomInsetPx - marginPx * 2f) *
                sizes.pickerMaxHeightFraction
            ).coerceAtLeast(0f)

        // Both rects are in window coordinates; subtracting the overlay's own origin
        // makes the placement independent of any status-bar/window offset.
        val root = rootBounds
        val anchorRect = if (root != null && anchor != null) {
            Rect(
                left = anchor.left - root.left,
                top = anchor.top - root.top,
                right = anchor.right - root.left,
                bottom = anchor.bottom - root.top,
            )
        } else {
            null
        }

        val placement = if (anchorRect != null && panelSize.height > 0) {
            val height = panelSize.height.toFloat().coerceAtMost(maxPanelHeightPx)
            val aboveSpace = anchorRect.top - topInsetPx - marginPx - gapPx
            val belowSpace =
                viewportHeight - bottomInsetPx - marginPx - anchorRect.bottom - gapPx
            val expandsUp = aboveSpace >= height || aboveSpace >= belowSpace
            val rawTop = if (expandsUp) {
                anchorRect.top - gapPx - height
            } else {
                anchorRect.bottom + gapPx
            }
            val left = anchorRect.left.coerceIn(
                marginPx,
                (viewportWidth - marginPx - panelWidthPx).coerceAtLeast(marginPx),
            )
            val top = rawTop.coerceIn(
                topInsetPx + marginPx,
                (viewportHeight - bottomInsetPx - marginPx - height)
                    .coerceAtLeast(topInsetPx + marginPx),
            )
            PickerPlacement(left = left, top = top, expandsUp = expandsUp)
        } else {
            null
        }

        val finalLeft = placement?.left
            ?: anchorRect?.left
            ?: ((viewportWidth - panelWidthPx) / 2f)
        val finalTop = placement?.top
            ?: anchorRect?.top
            ?: ((viewportHeight - maxPanelHeightPx) / 2f)
        val expandsUp = placement?.expandsUp ?: true
        // Wait for the first real measurement before fading in, so the panel never
        // appears at a stale position and then jumps.
        val progress by animateFloatAsState(
            targetValue = if (placement != null && panelSize.height > 0) 1f else 0f,
            animationSpec = tween(
                durationMillis = if (reduceMotion) 0 else Motion.MEDIUM,
                easing = Motion.EaseChrome,
            ),
            label = "host-picker-in",
        )
        val scale = 0.96f + 0.04f * progress
        val transformOrigin = TransformOrigin(0.5f, if (expandsUp) 1f else 0f)

        Box(
            Modifier
                .fillMaxSize()
                .background(
                    if (colors.dark) {
                        colors.background.copy(alpha = 0.34f)
                    } else {
                        colors.textPrimary.copy(alpha = 0.10f)
                    }
                )
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
        )

        // Placement, width and the measured size live on a plain wrapper Box. The
        // backdrop-backed glass node does not honour layout modifiers placed before
        // it in the same chain (offset/width/heightIn were dropped and the panel fell
        // back to a full-width, top-aligned card), so the glass only fills a wrapper
        // that already has its final geometry.
        Box(
            Modifier
                .offset {
                    IntOffset(finalLeft.roundToInt(), finalTop.roundToInt())
                }
                .width(with(density) { panelWidthPx.toDp() })
                .heightIn(max = with(density) { maxPanelHeightPx.toDp() })
                .onSizeChanged { panelSize = it }
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = progress
                        scaleX = scale
                        scaleY = scale
                        this.transformOrigin = transformOrigin
                    }
                    .glassSurface(GlassSurfaceStyle.Popup, shapes.largeShape)
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = spacing.xs),
                    content = content,
                )
            }
        }
    }
}

private data class PickerPlacement(
    val left: Float,
    val top: Float,
    val expandsUp: Boolean,
)

@Composable
internal fun PickerCancel(onDismiss: () -> Unit) {
    PickerFooterAction(label = "取消", onClick = onDismiss)
}

/** A footer action inside an anchored picker; [accent] marks the one non-dismiss action. */
@Composable
internal fun PickerFooterAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.xs, vertical = spacing.xxs)
            .height(sizes.pickerActionHeight)
            .clip(shapes.fullShape)
            .pressFeedback(shape = shapes.fullShape)
            .quietClickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (accent) colors.accent else colors.textSecondary,
        )
    }
}
