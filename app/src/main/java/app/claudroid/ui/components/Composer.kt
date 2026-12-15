package app.claudroid.ui.components

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpOffset
import app.claudroid.chat.PendingMessage
import app.claudroid.core.AttachmentRefs
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.glass.GlassSurfaceStyle
import app.claudroid.ui.glass.glassSurface
import app.claudroid.ui.text.MiddleEllipsisText
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.AppType
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.LocalHapticsEnabled
import app.claudroid.ui.theme.LocalReduceMotion

/** What the composer does with a hardware Enter key press. */
internal enum class ComposerEnterAction {
    /** Not Enter, a key-up, or Shift+Enter: let the field handle it (newline). */
    PassThrough,

    /** Enter but nothing to send (or the slash palette is open): swallow it. */
    Consume,

    /** Enter with a ready draft: send it. */
    Send,
}

/**
 * Enter sends the draft; Shift+Enter keeps the newline. The slash palette wins over
 * sending so a half-typed `/mod` never reaches the model, and an empty composer
 * consumes Enter instead of inserting a blank line.
 */
internal fun composerEnterAction(
    key: Key,
    type: KeyEventType,
    shiftPressed: Boolean,
    canSend: Boolean,
    paletteOpen: Boolean,
): ComposerEnterAction = when {
    type != KeyEventType.KeyDown -> ComposerEnterAction.PassThrough
    key != Key.Enter && key != Key.NumPadEnter -> ComposerEnterAction.PassThrough
    shiftPressed -> ComposerEnterAction.PassThrough
    paletteOpen -> ComposerEnterAction.Consume
    canSend -> ComposerEnterAction.Send
    else -> ComposerEnterAction.Consume
}

/**
 * The one composer shared by the landing page and the transcript.
 *
 * One glass panel holds every affordance — attach, the growing text field and
 * send/stop — instead of stacking a toolbar under the input. The top-bar model pill
 * owns model switching, so the composer stays a single uninterrupted surface.
 *
 * The panel is Panel glass and reads the root page backdrop, so it must stay a
 * sibling of the screen's captured content (never inside `.glassSource`). The slash
 * palette is a separate floating card above it for the same reason.
 *
 * The surface uses the medium shape rather than [ClaudroidTheme.shapes.fullShape]: a
 * capsule's radius is always half the current height, so the two 40dp action buttons
 * at the 6dp inset fall inside the corner arc and get clipped. The medium radius stays
 * clear of those buttons at the single-line height while still reading as a soft
 * capsule on one line. The action row centers the buttons vertically, so a growing
 * field keeps them balanced instead of pinning them to the bottom corner.
 */
@Composable
fun ClaudeComposer(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    running: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onAttach: () -> Unit,
    modifier: Modifier = Modifier,
    /** Picked files are chips above the field; the draft text itself stays clean. */
    attachments: List<AttachmentItem> = emptyList(),
    onRemoveAttachment: (String) -> Unit = {},
    editing: Boolean = false,
    onCancelEdit: () -> Unit = {},
    /** Follow-ups accepted while [running]; sent in order after the current turn. */
    queued: List<PendingMessage> = emptyList(),
    onCancelQueued: (String) -> Unit = {},
    focusRequester: FocusRequester? = null,
    slashCommands: List<SlashCommand> = emptyList(),
    onSlashAction: (SlashAction) -> Unit = {},
    /**
     * Model currently used by this draft. Null hides the pill (previews, screens
     * without a model). The pill sits above the panel so the top bar keeps three
     * controls, and the choice reads next to the text it will affect.
     */
    modelLabel: String? = null,
    modelMenuOpen: Boolean = false,
    onModelClick: (() -> Unit)? = null,
    modelMenu: (@Composable (DpOffset) -> Unit)? = null,
    /** Legacy glass state for the slash palette; the panel itself uses the root page glass. */
    frostedState: GlassState? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val shape = shapes.mediumShape
    val reduceMotion = LocalReduceMotion.current
    var slashOpen by rememberSaveable { mutableStateOf(false) }
    val activeQuery = slashQuery(value)
    val showSlashPalette = slashOpen && slashCommands.isNotEmpty() && activeQuery != null
    val fullShape = shapes.fullShape

    fun handleValueChange(next: String) {
        if (opensSlashPalette(value, next)) slashOpen = true
        if (slashQuery(next) == null) slashOpen = false
        onValueChange(next)
    }

    // A modal card should be the first thing Back dismisses, ahead of the screen's
    // route handler. Sheets and dialogs elsewhere follow the same last-registered rule.
    BackHandler(enabled = showSlashPalette) { slashOpen = false }

    // `glassSurface` already paints the neutral 1dp rim; adding another solidBorder on
    // top (especially white-tinted in dark mode) doubled the edge. Only the focus ring
    // is drawn here, and it fades out completely when unfocused.
    val borderColor by animateColorAsState(
        targetValue = if (focused) colors.accent else Color.Transparent,
        animationSpec = tween(Motion.MEDIUM, easing = Motion.EaseChrome),
        label = "composer-border",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (focused) sizes.composerFocusBorder else sizes.hairline,
        animationSpec = tween(Motion.MEDIUM, easing = Motion.EaseChrome),
        label = "composer-border-width",
    )

    // While a turn runs, an empty field still means Stop; as soon as there is text
    // the same button sends, and ChatController queues the message behind the
    // current turn. That keeps long subagent runs from locking the composer.
    // A picked attachment also counts as content: an image with no caption is a
    // complete message on its own.
    val hasContent = value.isNotBlank() || attachments.isNotEmpty()
    val showStop = running && !hasContent
    val enabled = showStop || hasContent
    val placeholderText =
        if (attachments.isNotEmpty()) "为附件补充说明…（可选）" else placeholder
    val sendColor by animateColorAsState(
        targetValue = if (enabled) colors.accent else colors.surfaceRaised,
        animationSpec = tween(Motion.MEDIUM, easing = Motion.EaseChrome),
        label = "send-color",
    )
    val focusModifier = if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier

    // Shared by the IME action key and hardware Enter so both feel like the send button.
    fun sendFromKeyboard() {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSend()
    }

    Column(
        modifier
            .fillMaxWidth()
            .padding(
                horizontal = sizes.composerHorizontalPadding,
                vertical = sizes.composerVerticalPadding,
            )
    ) {
        AnimatedVisibility(
            visible = showSlashPalette,
            enter = expandVertically(
                animationSpec = tween(
                    if (reduceMotion) 0 else Motion.MEDIUM,
                    easing = Motion.EaseChrome,
                ),
                expandFrom = Alignment.Bottom,
            ) + fadeIn(tween(if (reduceMotion) 0 else Motion.FAST)),
            exit = shrinkVertically(
                animationSpec = tween(if (reduceMotion) 0 else Motion.FAST),
                shrinkTowards = Alignment.Bottom,
            ) + fadeOut(tween(if (reduceMotion) 0 else Motion.FAST)),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // The card must not swallow the keyboard's space. Cap it at half of the
                // composer's available height; the list scrolls inside.
                val paletteMaxHeight = minOf(sizes.slashPaletteMaxHeight, maxHeight * 0.55f)
                SlashPalette(
                    commands = slashCommands,
                    query = activeQuery.orEmpty(),
                    onPick = { command ->
                        slashOpen = false
                        handleValueChange("")
                        onSlashAction(command.action)
                    },
                    frostedState = frostedState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = paletteMaxHeight)
                        .padding(bottom = spacing.xs),
                )
            }
        }
        AnimatedVisibility(
            visible = editing,
            enter = expandVertically(tween(Motion.MEDIUM, easing = Motion.EaseChrome)) +
                fadeIn(tween(Motion.FAST)),
            exit = shrinkVertically(tween(Motion.FAST)) + fadeOut(tween(Motion.FAST)),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = spacing.xxs)
                    .clip(fullShape)
                    .background(colors.accentSoft)
                    .padding(
                        start = spacing.sm,
                        end = spacing.xxs,
                        top = spacing.xxs,
                        bottom = spacing.xxs,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AppIcons.Edit,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(sizes.composerEditIcon),
                )
                Spacer(Modifier.width(spacing.xs))
                Text(
                    "正在编辑消息，发送后将从这里重新开始",
                    style = AppType.captionTight,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .size(sizes.queueCancel)
                        .clip(fullShape)
                        .hapticClickable(onClick = onCancelEdit),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Close,
                        contentDescription = "取消编辑",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(sizes.composerCancelIcon),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = queued.isNotEmpty(),
            enter = expandVertically(tween(Motion.FAST, easing = Motion.EaseChrome)) +
                fadeIn(tween(Motion.FAST)),
            exit = shrinkVertically(tween(Motion.FAST)) + fadeOut(tween(Motion.FAST)),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(bottom = spacing.xxs),
                verticalArrangement = Arrangement.spacedBy(spacing.xxs),
            ) {
                Text(
                    "${queued.size} 条消息排队中 · 本轮结束后自动发送",
                    style = AppType.queueCount,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(horizontal = spacing.xxs),
                )
                queued.forEach { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(fullShape)
                            .background(colors.surfaceRaised)
                            .padding(
                                start = spacing.sm,
                                end = spacing.xxs,
                                top = spacing.xxs,
                                bottom = spacing.xxs,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            AttachmentRefs.strip(item.text).replace('\n', ' ').ifBlank { "附件" },
                            style = AppType.captionTight,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            Modifier
                                .size(sizes.queueCancel)
                                .clip(fullShape)
                                .hapticClickable { onCancelQueued(item.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                AppIcons.Close,
                                contentDescription = "取消排队消息",
                                tint = colors.textTertiary,
                                modifier = Modifier.size(sizes.queueCancelIcon),
                            )
                        }
                    }
                }
            }
        }

        if (modelLabel != null) {
            ComposerModelPill(
                label = modelLabel,
                menuOpen = modelMenuOpen,
                onClick = { onModelClick?.invoke() },
                menu = modelMenu,
                modifier = Modifier.padding(bottom = spacing.xs),
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .glassSurface(GlassSurfaceStyle.Panel, shape)
                .border(borderWidth, borderColor, shape)
                .animateContentSize()
                .padding(sizes.composerInset)
                .heightIn(min = sizes.composerMinHeight),
        ) {
            if (attachments.isNotEmpty()) {
                ComposerAttachmentTray(
                    attachments = attachments,
                    onRemove = onRemoveAttachment,
                    modifier = Modifier.padding(
                        start = sizes.composerFieldHorizontal,
                        end = sizes.composerFieldHorizontal,
                        bottom = spacing.xs,
                    ),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                // Buttons pin to the bottom corner while a multi-line draft grows
                // upward, so send never drifts to the middle of a tall field.
                verticalAlignment = Alignment.Bottom,
            ) {
                // Fixed 40dp target on the wrapper; the glass fills it.
                Box(Modifier.size(sizes.composerAction)) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .pressFeedback(shape = fullShape, dragMorph = true)
                            .glassSurface(GlassSurfaceStyle.Chrome, fullShape)
                            .quietClickable(onClick = onAttach),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            AppIcons.Plus,
                            contentDescription = "添加附件",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(sizes.composerIcon),
                        )
                    }
                }
                Spacer(Modifier.width(spacing.xxs))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            placeholderText,
                            style = AppType.userBody,
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(
                                horizontal = sizes.composerFieldHorizontal,
                                vertical = sizes.composerFieldVertical,
                            ),
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = ::handleValueChange,
                        textStyle = AppType.userBody.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accent),
                        // About five lines: enough for a normal prompt, capped so the
                        // composer never swallows the transcript; the field scrolls.
                        maxLines = 5,
                        // Soft keyboards show a Send action; hardware Enter is
                        // intercepted below so one key press never fires both paths.
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (!showSlashPalette && hasContent) sendFromKeyboard()
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = sizes.composerFieldHorizontal,
                                vertical = sizes.composerFieldVertical,
                            )
                            .then(focusModifier)
                            .onPreviewKeyEvent { event ->
                                when (
                                    composerEnterAction(
                                        key = event.key,
                                        type = event.type,
                                        shiftPressed = event.isShiftPressed,
                                        canSend = hasContent,
                                        paletteOpen = showSlashPalette,
                                    )
                                ) {
                                    ComposerEnterAction.Send -> {
                                        sendFromKeyboard()
                                        true
                                    }
                                    ComposerEnterAction.Consume -> true
                                    ComposerEnterAction.PassThrough -> false
                                }
                            }
                            .onFocusChanged { focused = it.isFocused },
                    )
                }
                Spacer(Modifier.width(spacing.xxs))
                Box(
                    Modifier
                        .size(sizes.composerAction)
                        // The morph layer already presses to chromeScale; a second legacy
                        // scale on the same button would compound into a 0.90 press.
                        .pressFeedback(shape = fullShape, dragMorph = true)
                        .clip(fullShape)
                        .background(sendColor)
                        .hapticClickable(enabled = enabled) {
                            if (showStop) onStop() else onSend()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (showStop) {
                        Icon(
                            AppIcons.Stop,
                            contentDescription = "停止",
                            tint = colors.onAccent,
                            modifier = Modifier.size(sizes.composerStopIcon),
                        )
                    } else {
                        Icon(
                            AppIcons.ArrowUp,
                            contentDescription = "发送",
                            tint = if (enabled) colors.onAccent else colors.textTertiary,
                            modifier = Modifier.size(sizes.composerIcon),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(sizes.composerFootnoteGap))
        Text(
            if (running && hasContent) "任务执行中，发送后将排队，本轮结束后自动发送。"
            else "Agent 可能修改系统文件，请确认它执行的命令。",
            style = AppType.footnote,
            color = colors.textTertiary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Compact model capsule above the composer panel.
 *
 * Anchored to its own measured width so the dropdown right-aligns with the pill's
 * trailing edge; M3 clamps the negative offset when the menu is wider than the pill.
 */
@Composable
private fun ComposerModelPill(
    label: String,
    menuOpen: Boolean,
    onClick: () -> Unit,
    menu: (@Composable (DpOffset) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val density = LocalDensity.current
    var pillWidth by remember { mutableStateOf(sizes.zero) }
    Box(
        modifier
            .height(sizes.hostPillHeight)
            .widthIn(max = sizes.modelPillMaxWidth)
            .onSizeChanged { pillWidth = with(density) { it.width.toDp() } },
    ) {
        Row(
            Modifier
                .fillMaxHeight()
                .pressFeedback(shape = shapes.fullShape, dragMorph = true)
                .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape)
                .quietClickable(onClick = onClick)
                .padding(horizontal = sizes.modelPillHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ClaudeMark(size = sizes.hostPillIcon, color = colors.accent)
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
        menu?.invoke(
            DpOffset(
                (pillWidth - ModelMenuWidth).coerceAtMost(sizes.zero),
                sizes.titleMenuVerticalOffset,
            )
        )
    }
}

@Preview(
    name = "输入栏 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "输入栏 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ComposerPreview() {
    GlassPreviewHost {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            ClaudeComposer(
                value = "",
                onValueChange = {},
                placeholder = "有什么可以帮你的？",
                running = false,
                onSend = {},
                onStop = {},
                onAttach = {},
                modelLabel = "Opus · claude-opus-4-5-20251101",
            )
        }
    }
}

@Preview(
    name = "输入栏 · 带附件",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun ComposerAttachmentsPreview() {
    GlassPreviewHost {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            ClaudeComposer(
                value = "",
                onValueChange = {},
                placeholder = "有什么可以帮你的？",
                running = false,
                attachments = listOf(
                    AttachmentItem("attachments/photo.jpg", "photo.jpg", null, isImage = true),
                    AttachmentItem("attachments/扫描.pdf", "扫描.pdf", null, isImage = false),
                ),
                onRemoveAttachment = {},
                onSend = {},
                onStop = {},
                onAttach = {},
            )
        }
    }
}
