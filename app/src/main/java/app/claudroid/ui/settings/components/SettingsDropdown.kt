package app.claudroid.ui.settings.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.claudroid.ui.components.Motion
import app.claudroid.ui.components.pressFeedback
import app.claudroid.ui.components.quietClickable
import app.claudroid.ui.glass.GlassSurfaceStyle
import app.claudroid.ui.glass.glassSurface
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.LocalReduceMotion
import app.claudroid.ui.theme.SettingsType
import kotlin.math.roundToInt

/** One choice in a [SettingsDropdown]. [description] is shown as a second menu line. */
data class SettingsOption(
    val value: String,
    val label: String,
    val description: String? = null,
)

/**
 * A settings choice field.
 *
 * The trigger is a solid, field-sized row. The list itself is hosted by
 * [SettingsScaffold] as a sibling of the sampled content, so it can use the Popup glass
 * material and stay inside the same window (a Dialog/Popup window cannot sample the
 * page behind it). When no scaffold is present — an isolated preview, for example —
 * the trigger stays inert instead of opening a detached window.
 *
 * Menus are anchored to the measured trigger in window coordinates and open downwards
 * unless the viewport below cannot fit them; then they flip upwards. The menu is exactly
 * as wide as the trigger and scrolls when the options exceed its cap.
 */
@Composable
fun SettingsDropdown(
    label: String,
    value: String,
    options: List<SettingsOption>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    helper: String? = null,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val shapes = ClaudroidTheme.shapes
    val host = LocalSettingsMenuHost.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val bounds = remember { TriggerBounds() }
    val selected = options.firstOrNull { it.value == value }
    val selectedLabel = selected?.label ?: value
    val canOpen = enabled && host != null
    SettingsFieldShell(
        label = label,
        borderColor = settingsBorderColor(),
        modifier = modifier,
        helper = helper,
        shellModifier = Modifier
            // Window coordinates: the overlay is mounted at the scaffold root and
            // subtracts its own origin before placing the menu.
            .onGloballyPositioned { bounds.rect = it.boundsInWindow() }
            .pressFeedback(enabled = canOpen, shape = shapes.smallShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = canOpen,
                onClickLabel = "选择$label",
                role = Role.Button,
            ) {
                val anchor = bounds.rect
                if (anchor != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    // Tapping a choice should not leave the keyboard over the menu.
                    focusManager.clearFocus()
                    host?.show(
                        SettingsMenuRequest(
                            title = label,
                            selectedValue = value,
                            options = options,
                            anchor = anchor,
                            onSelect = onSelect,
                        )
                    )
                }
            }
            .semantics { stateDescription = selectedLabel },
    ) {
        Text(
            selectedLabel,
            style = SettingsType.value,
            color = if (canOpen) colors.textPrimary else colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            AppIcons.ChevronDown,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(sizes.settingsChevron),
        )
    }
}

/** Window-space bounds of the trigger; only the tap handler reads them. */
private class TriggerBounds {
    var rect: Rect? = null
}

/** One open dropdown, owned by [SettingsScaffold] until dismissed. */
internal class SettingsMenuRequest(
    val title: String,
    val selectedValue: String,
    val options: List<SettingsOption>,
    val anchor: Rect,
    val onSelect: (String) -> Unit,
)

/**
 * Hoisted menu state. The scaffold creates one instance per page, so leaving the page
 * disposes its open menu with it.
 */
@Stable
internal class SettingsMenuHostState {
    var request by mutableStateOf<SettingsMenuRequest?>(null)
        private set

    fun show(request: SettingsMenuRequest) {
        this.request = request
    }

    fun dismiss() {
        request = null
    }
}

@Composable
internal fun rememberSettingsMenuHostState(): SettingsMenuHostState =
    remember { SettingsMenuHostState() }

/** Null in previews or any host that does not provide a scaffold. */
internal val LocalSettingsMenuHost = staticCompositionLocalOf<SettingsMenuHostState?> { null }

/** A rectangle in overlay-local pixels. */
internal data class SettingsMenuAnchor(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val bottom: Float get() = top + height
}

/** The clamped menu rectangle plus the side it grew towards. */
internal data class SettingsMenuPlacement(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val opensUp: Boolean,
)

/**
 * Flip rule for the dropdown. It prefers opening below and flips up only when the
 * content cannot fit below but can above; when neither side fits, the roomier side
 * wins (the list scrolls inside its capped height). An exact fit counts as fitting,
 * and a zero-height menu always opens down.
 *
 * Pure and pixel-based so the boundary cases can be pinned by JVM tests.
 */
internal fun shouldOpenAbove(
    spaceBelow: Float,
    spaceAbove: Float,
    desiredHeight: Float,
): Boolean {
    if (desiredHeight <= 0f) return false
    if (spaceBelow >= desiredHeight) return false
    if (spaceAbove >= desiredHeight) return true
    return spaceAbove > spaceBelow
}

/**
 * Places the dropdown under (or over) its trigger. The width is the trigger width,
 * clamped to the viewport; the height is capped at [maxHeightFraction] of the usable
 * area and at the room on the chosen side. The final rectangle is clamped inside the
 * safe area so an anchor near an edge can never place the menu off-screen.
 */
internal fun placeSettingsMenu(
    anchor: SettingsMenuAnchor,
    viewportWidth: Float,
    safeTop: Float,
    safeBottom: Float,
    desiredHeight: Float,
    gap: Float,
    maxHeightFraction: Float,
): SettingsMenuPlacement {
    val width = anchor.width.coerceIn(0f, viewportWidth.coerceAtLeast(0f))
    val left = anchor.left.coerceIn(0f, (viewportWidth - width).coerceAtLeast(0f))
    val usable = (safeBottom - safeTop).coerceAtLeast(0f)
    val cap = usable * maxHeightFraction.coerceIn(0f, 1f)
    val desired = desiredHeight.coerceAtLeast(0f).coerceAtMost(cap)
    val belowStart = (anchor.bottom + gap).coerceAtLeast(safeTop)
    val spaceBelow = (safeBottom - belowStart).coerceAtLeast(0f)
    val aboveEnd = (anchor.top - gap).coerceAtMost(safeBottom)
    val spaceAbove = (aboveEnd - safeTop).coerceAtLeast(0f)
    val opensUp = shouldOpenAbove(spaceBelow, spaceAbove, desired)
    val side = if (opensUp) spaceAbove else spaceBelow
    val height = minOf(desired, side).coerceAtLeast(0f)
    val rawTop = if (opensUp) aboveEnd - height else belowStart
    val top = rawTop.coerceIn(safeTop, (safeBottom - height).coerceAtLeast(safeTop))
    return SettingsMenuPlacement(left, top, width, height, opensUp)
}

/**
 * The in-window menu: a dim scrim plus a Popup-glass list anchored to the trigger.
 * Taps on the scrim and the system back dismiss it; a tap inside selects and closes.
 * The first frame is laid out invisibly so the measured height can drive the flip
 * decision before the menu fades in.
 */
@Composable
internal fun SettingsDropdownOverlay(
    request: SettingsMenuRequest,
    onDismiss: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val shapes = ClaudroidTheme.shapes
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    var menuSize by remember { mutableStateOf(IntSize.Zero) }
    var measured by remember { mutableStateOf(false) }
    val fade by animateFloatAsState(
        targetValue = if (measured) 1f else 0f,
        animationSpec = tween(
            if (reduceMotion) 0 else Motion.FAST,
            easing = Motion.EaseChrome,
        ),
        label = "settings-menu-alpha",
    )
    BackHandler(onBack = onDismiss)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBounds = it.boundsInWindow() },
    ) {
        val viewportWidth = constraints.maxWidth.toFloat()
        val viewportHeight = constraints.maxHeight.toFloat()
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val marginPx = with(density) { spacing.xs.toPx() }
        val safeTop = with(density) { insets.calculateTopPadding().toPx() } + marginPx
        val safeBottom = viewportHeight -
            with(density) { insets.calculateBottomPadding().toPx() } - marginPx
        val gap = with(density) { sizes.pickerAnchorGap.toPx() }
        val root = rootBounds
        val anchor = if (root != null) {
            SettingsMenuAnchor(
                left = request.anchor.left - root.left,
                top = request.anchor.top - root.top,
                width = request.anchor.width,
                height = request.anchor.height,
            )
        } else {
            null
        }
        val placement = if (anchor != null && menuSize.height > 0) {
            placeSettingsMenu(
                anchor = anchor,
                viewportWidth = viewportWidth,
                safeTop = safeTop,
                safeBottom = safeBottom,
                desiredHeight = menuSize.height.toFloat(),
                gap = gap,
                maxHeightFraction = sizes.settingsMenuMaxHeightFraction,
            )
        } else {
            null
        }
        val usable = (safeBottom - safeTop).coerceAtLeast(0f)
        val maxMenuHeightPx = placement?.height
            ?: (usable * sizes.settingsMenuMaxHeightFraction.coerceIn(0f, 1f))
        val left = placement?.left ?: (anchor?.left ?: 0f)
        val top = placement?.top ?: (anchor?.bottom ?: 0f)
        val widthPx = placement?.width ?: (anchor?.width ?: 0f)
        val menuMaxHeight = with(density) { maxMenuHeightPx.toDp() }

        // Dim only, no blur: the page stays legible behind the list, and the glass
        // menu itself does the material work.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = fade }
                .background(
                    if (colors.dark) {
                        colors.background.copy(alpha = 0.36f)
                    } else {
                        colors.textPrimary.copy(alpha = 0.16f)
                    }
                )
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        )

        // glassSurface can swallow layout modifiers that precede it in the same
        // modifier chain (single-axis width/height/offset and onSizeChanged stop
        // applying), which on device collapsed the menu to the top edge and kept
        // menuSize at zero. Keep the geometry on a plain outer Box; the inner
        // surface only fills it and carries the material.
        Box(
            Modifier
                .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                .width(with(density) { widthPx.toDp() })
                .heightIn(max = menuMaxHeight)
                .onSizeChanged { size ->
                    menuSize = size
                    if (size.height > 0) measured = true
                },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = fade
                        val scale = 0.985f + 0.015f * fade
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(shapes.mediumShape)
                    .glassSurface(GlassSurfaceStyle.Popup, shapes.mediumShape)
                    // The menu is glass itself; taps inside must not fall through to
                    // the scrim and close it while the user is choosing.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { paneTitle = request.title },
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = menuMaxHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(spacing.xxs),
                ) {
                    request.options.forEach { option ->
                        SettingsMenuRow(
                            option = option,
                            selected = option.value == request.selectedValue,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                request.onSelect(option.value)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuRow(
    option: SettingsOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val shapes = ClaudroidTheme.shapes
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.settingsMenuRowMinHeight)
            .clip(shapes.smallShape)
            .background(if (selected) colors.surfaceRaised else Color.Transparent)
            .quietClickable(onClick = onClick)
            .semantics {
                role = Role.RadioButton
                stateDescription = if (selected) "已选择" else "未选择"
            }
            .padding(horizontal = spacing.sm, vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                option.label,
                style = SettingsType.value,
                color = if (selected) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (option.description != null) {
                Text(
                    option.description,
                    style = SettingsType.rowSubtitle,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(top = spacing.xxs),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Spacer(Modifier.width(spacing.xs))
            Icon(
                AppIcons.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(sizes.settingsCheckIcon),
            )
        }
    }
}
