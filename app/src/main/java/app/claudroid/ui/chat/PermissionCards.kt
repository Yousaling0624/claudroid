package app.claudroid.ui.chat

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.claudroid.chat.AskAnswer
import app.claudroid.chat.AskQuestion
import app.claudroid.chat.AskQuestionOption
import app.claudroid.chat.AskUserQuestionInput
import app.claudroid.chat.PendingPermission
import app.claudroid.chat.PendingPermissionFormat
import app.claudroid.chat.buildAskAnswers
import app.claudroid.ui.components.pressFeedback
import app.claudroid.ui.components.quietClickable
import app.claudroid.ui.settings.components.settingsBorderColor
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.AppType
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.LocalHapticsEnabled
import app.claudroid.ui.theme.MonoFamily
import app.claudroid.ui.theme.SettingsType
import kotlinx.coroutines.delay

/**
 * Inline approval card for a tool call that a remote host forwarded to the phone.
 *
 * The daemon fails closed: no answer (or a dropped connection) denies the call, so this
 * card only presents the decision and never enforces the deadline itself. Buttons stay
 * enabled after the countdown hits zero because the host clamps clock skew to its own
 * 5–130s window; the status line is the warning, not a lock.
 */
@Composable
fun PermissionCard(
    permission: PendingPermission,
    onRespond: (allow: Boolean, always: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClaudroidTheme.colors
    val spacing = ClaudroidTheme.spacing
    val remainingMs = rememberRemainingMs(permission.requestId, permission.expiresAt)
    val remainingSeconds = remainingSeconds(remainingMs)
    var busy by remember(permission.requestId) { mutableStateOf(false) }
    val expired = permission.expiresAt > 0 && remainingMs <= 0 && !busy
    val heading = remember(permission.title, permission.toolName) {
        PendingPermissionFormat.heading(permission)
    }
    val summary = remember(permission.inputJson) {
        PendingPermissionFormat.summary(permission.inputJson)
    }
    val description = permission.description?.trim().orEmpty()

    fun respond(allow: Boolean, always: Boolean) {
        if (busy) return
        busy = true
        onRespond(allow, always)
    }

    CardShell(expired = expired, modifier = modifier) {
        CardHeader(
            icon = AppIcons.Shield,
            title = heading,
            status = permissionStatusLine(permission.expiresAt, remainingSeconds, busy, expired),
            expired = expired,
            pill = permission.toolName.ifBlank { null },
        )
        if (description.isNotEmpty()) {
            Spacer(Modifier.height(spacing.xs))
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (summary.isNotEmpty()) {
            Spacer(Modifier.height(spacing.xs))
            SummaryBlock(summary)
        }
        Spacer(Modifier.height(spacing.xs))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                BusyIndicator()
                Spacer(Modifier.width(spacing.xxs))
            }
            CardAction(
                label = "拒绝",
                onClick = { respond(allow = false, always = false) },
                enabled = !busy,
                foreground = colors.danger,
                modifier = Modifier.weight(1f),
            )
            CardAction(
                label = "本会话总是允许",
                onClick = { respond(allow = true, always = true) },
                enabled = !busy,
                modifier = Modifier.weight(1.5f),
            )
            CardAction(
                label = "允许一次",
                onClick = { respond(allow = true, always = false) },
                enabled = !busy,
                fill = colors.accentSoft,
                foreground = colors.textPrimary,
                bordered = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Inline card for an `AskUserQuestion` tool call forwarded by a remote host.
 *
 * The selected labels (or free-form text) become `updatedInput.answers`, keyed by the
 * exact question text. [input] is null when the host sent a payload this client cannot
 * parse; the card then offers only "跳过" instead of letting an empty answer run the
 * tool. A timeout also skips the question rather than leaving the CLI parked.
 */
@Composable
fun QuestionCard(
    permission: PendingPermission,
    input: AskUserQuestionInput?,
    onSubmit: (Map<String, String>) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    /** Preview seam: production cards always start with every question unanswered. */
    initialAnswers: List<AskAnswer> = emptyList(),
    questionsMaxHeight: Dp = ClaudroidTheme.sizes.permissionQuestionsMaxHeight,
) {
    val colors = ClaudroidTheme.colors
    val spacing = ClaudroidTheme.spacing
    val remainingMs = rememberRemainingMs(permission.requestId, permission.expiresAt)
    val remainingSeconds = remainingSeconds(remainingMs)
    var busy by remember(permission.requestId) { mutableStateOf(false) }
    val expired = permission.expiresAt > 0 && remainingMs <= 0 && !busy
    val questions = input?.questions.orEmpty()
    val answers = remember(permission.requestId, input) {
        mutableStateListOf<AskAnswer>().apply {
            repeat(questions.size) { index ->
                add(initialAnswers.getOrNull(index) ?: AskAnswer())
            }
        }
    }
    val completeAnswers = buildAskAnswers(questions, answers)
    val complete = completeAnswers != null

    fun update(index: Int, transform: (AskAnswer) -> AskAnswer) {
        answers[index] = transform(answers[index])
    }

    fun choose(index: Int, option: AskQuestionOption) {
        val question = questions[index]
        update(index) { current ->
            if (question.multiSelect) {
                val selected = if (option.label in current.selected) {
                    current.selected - option.label
                } else {
                    current.selected + option.label
                }
                current.copy(selected = selected)
            } else {
                current.copy(selected = setOf(option.label), otherSelected = false)
            }
        }
    }

    fun toggleOther(index: Int) {
        update(index) { current ->
            if (current.otherSelected) {
                current.copy(otherSelected = false, otherText = "")
            } else {
                current.copy(
                    otherSelected = true,
                    // Single-select and "其他" are mutually exclusive; multi-select may
                    // keep both, exactly like the Flutter card.
                    selected = if (questions[index].multiSelect) current.selected else emptySet(),
                )
            }
        }
    }

    fun submit() {
        if (busy || expired) return
        val map = buildAskAnswers(questions, answers) ?: return
        busy = true
        onSubmit(map)
    }

    fun skip() {
        if (busy) return
        busy = true
        onSkip()
    }

    CardShell(expired = expired, modifier = modifier) {
        CardHeader(
            icon = AppIcons.Sparkle,
            title = "Claude 有问题要问你",
            status = questionStatusLine(permission.expiresAt, remainingSeconds, busy, expired),
            expired = expired,
            pill = "提问",
        )
        Spacer(Modifier.height(spacing.xs))
        if (questions.isEmpty()) {
            Text(
                "这次提问的内容无法解析，请跳过。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = questionsMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                questions.forEachIndexed { index, question ->
                    QuestionBlock(
                        question = question,
                        answer = answers[index],
                        onChoose = { option -> choose(index, option) },
                        onToggleOther = { toggleOther(index) },
                        onOtherText = { text ->
                            update(index) { it.copy(otherText = text) }
                        },
                        last = index == questions.lastIndex,
                    )
                }
            }
        }
        Spacer(Modifier.height(spacing.xs))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                BusyIndicator()
                Spacer(Modifier.width(spacing.xs))
            }
            Spacer(Modifier.weight(1f))
            CardAction(
                label = "跳过",
                onClick = ::skip,
                enabled = !busy,
                foreground = colors.danger,
            )
            Spacer(Modifier.width(spacing.xxs))
            CardAction(
                label = "提交回答",
                onClick = ::submit,
                enabled = !busy && !expired && complete,
                fill = colors.accentSoft,
                foreground = colors.textPrimary,
                bordered = false,
            )
        }
        if (!complete && questions.isNotEmpty() && !busy) {
            Spacer(Modifier.height(spacing.xxs))
            Text(
                "请回答全部问题后提交，或选择跳过",
                style = AppType.caption,
                color = colors.textTertiary,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ------------------------------------------------------------------ card chrome

@Composable
private fun CardShell(
    expired: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    Column(
        modifier
            .fillMaxWidth()
            .clip(shapes.largeShape)
            .background(colors.surface)
            .border(
                width = sizes.hairline,
                color = if (expired) colors.danger.copy(alpha = 0.4f) else settingsBorderColor(),
                shape = shapes.largeShape,
            )
            .padding(horizontal = spacing.sm, vertical = spacing.sm),
        content = content,
    )
}

@Composable
private fun CardHeader(
    icon: ImageVector,
    title: String,
    status: String,
    expired: Boolean,
    pill: String?,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(sizes.permissionIconTile)
                .clip(CircleShape)
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(sizes.permissionIconGlyph),
            )
        }
        Spacer(Modifier.width(spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = SettingsType.rowTitle,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(spacing.xxs / 2))
            Text(
                status,
                style = AppType.caption,
                color = if (expired) colors.danger else colors.textTertiary,
            )
        }
        if (!pill.isNullOrEmpty()) {
            Spacer(Modifier.width(spacing.xs))
            Box(
                Modifier
                    .clip(shapes.fullShape)
                    .background(colors.surfaceRaised)
                    .border(sizes.hairline, settingsBorderColor(), shapes.fullShape)
                    .padding(horizontal = spacing.xs, vertical = spacing.xxs / 2),
            ) {
                Text(
                    pill,
                    style = AppType.caption,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SummaryBlock(text: String) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shapes.smallShape)
            .background(colors.surfaceRaised)
            .border(sizes.hairline, settingsBorderColor(), shapes.smallShape)
            .padding(horizontal = spacing.xs, vertical = spacing.xs),
    ) {
        Text(
            text,
            style = AppType.captionTight.copy(fontFamily = MonoFamily),
            color = colors.textPrimary,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CardAction(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    fill: Color = ClaudroidTheme.colors.surfaceRaised,
    foreground: Color = ClaudroidTheme.colors.textSecondary,
    bordered: Boolean = true,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    Box(
        modifier
            .pressFeedback(enabled = enabled, shape = shapes.fullShape)
            .clip(shapes.fullShape)
            .background(fill)
            .then(
                // `surfaceRaised` coincides with `surface` in dark mode; the hairline
                // keeps quiet buttons from reading as bare labels there.
                if (bordered) {
                    Modifier.border(sizes.hairline, settingsBorderColor(), shapes.fullShape)
                } else {
                    Modifier
                },
            )
            .quietClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = spacing.sm, vertical = spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = AppType.captionMedium,
            color = if (enabled) foreground else colors.textTertiary.copy(alpha = 0.4f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BusyIndicator() {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    CircularProgressIndicator(
        modifier = Modifier.size(sizes.permissionBusyIndicator),
        color = colors.textTertiary,
        strokeWidth = sizes.hairline * 1.5f,
    )
}

// --------------------------------------------------------------- question rows

@Composable
private fun QuestionBlock(
    question: AskQuestion,
    answer: AskAnswer,
    onChoose: (AskQuestionOption) -> Unit,
    onToggleOther: () -> Unit,
    onOtherText: (String) -> Unit,
    last: Boolean,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = if (last) spacing.xxs else spacing.sm),
    ) {
        if (question.header.isNotEmpty()) {
            Box(
                Modifier
                    .clip(shapes.fullShape)
                    .background(colors.surfaceRaised)
                    .border(sizes.hairline, settingsBorderColor(), shapes.fullShape)
                    .padding(horizontal = spacing.xs, vertical = spacing.xxs / 2),
            ) {
                Text(question.header, style = AppType.caption, color = colors.textTertiary)
            }
            Spacer(Modifier.height(spacing.xxs))
        }
        Text(
            question.question,
            style = SettingsType.rowTitle,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(spacing.xs))
        question.options.forEach { option ->
            QuestionOptionRow(
                selected = option.label in answer.selected,
                label = option.label,
                description = option.description,
                multiSelect = question.multiSelect,
                onClick = { onChoose(option) },
            )
            Spacer(Modifier.height(spacing.xxs))
        }
        QuestionOptionRow(
            selected = answer.otherSelected,
            label = "其他",
            description = "自行输入回答",
            multiSelect = question.multiSelect,
            onClick = onToggleOther,
        )
        if (answer.otherSelected) {
            Spacer(Modifier.height(spacing.xxs))
            OtherInput(value = answer.otherText, onValueChange = onOtherText)
        }
    }
}

@Composable
private fun QuestionOptionRow(
    selected: Boolean,
    label: String,
    description: String,
    multiSelect: Boolean,
    onClick: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val interaction = remember { MutableInteractionSource() }
    fun tick() {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    val toggle = if (multiSelect) {
        Modifier.toggleable(
            value = selected,
            interactionSource = interaction,
            indication = null,
            role = Role.Checkbox,
            onValueChange = {
                tick()
                onClick()
            },
        )
    } else {
        Modifier.selectable(
            selected = selected,
            interactionSource = interaction,
            indication = null,
            role = Role.RadioButton,
            onClick = {
                tick()
                onClick()
            },
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shapes.smallShape)
            .background(if (selected) colors.accentSoft else colors.surfaceRaised)
            .border(
                sizes.hairline,
                if (selected) Color.Transparent else settingsBorderColor(),
                shapes.smallShape,
            )
            .then(toggle)
            .padding(horizontal = spacing.xs, vertical = spacing.xs),
        verticalAlignment = Alignment.Top,
    ) {
        OptionIndicator(selected = selected, multiSelect = multiSelect)
        Spacer(Modifier.width(spacing.xs))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            if (description.isNotEmpty()) {
                Spacer(Modifier.height(spacing.xxs / 2))
                Text(
                    description,
                    style = AppType.caption,
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun OptionIndicator(selected: Boolean, multiSelect: Boolean) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val shape = if (multiSelect) {
        RoundedCornerShape(sizes.permissionOptionRadius)
    } else {
        CircleShape
    }
    Box(
        Modifier
            .padding(top = ClaudroidTheme.spacing.xxs / 2)
            .size(sizes.permissionOptionIndicator)
            .clip(shape)
            .background(if (selected) colors.accent else Color.Transparent)
            .border(
                width = sizes.hairline * 1.4f,
                color = if (selected) colors.accent else settingsBorderColor(),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!selected) return@Box
        if (multiSelect) {
            Icon(
                AppIcons.Check,
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(sizes.permissionOptionIndicator * 0.65f),
            )
        } else {
            Box(
                Modifier
                    .size(sizes.permissionOptionIndicatorInner)
                    .clip(CircleShape)
                    .background(colors.onAccent),
            )
        }
    }
}

@Composable
private fun OtherInput(value: String, onValueChange: (String) -> Unit) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.smallShape)
            .background(colors.surfaceRaised)
            .border(sizes.hairline, settingsBorderColor(), shapes.smallShape)
            .padding(horizontal = spacing.sm, vertical = spacing.xs),
        textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.accent),
        maxLines = 3,
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(
                        "输入自定义回答…",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                    )
                }
                inner()
            }
        },
    )
}

// --------------------------------------------------------------------- status

@Composable
private fun rememberRemainingMs(requestId: String, expiresAt: Long): Long {
    val remaining by produceState(
        initialValue = PendingPermissionFormat.remainingMs(expiresAt, System.currentTimeMillis()),
        requestId,
        expiresAt,
    ) {
        if (expiresAt <= 0) return@produceState
        while (true) {
            val left = PendingPermissionFormat.remainingMs(expiresAt, System.currentTimeMillis())
            value = left
            if (left <= 0) break
            delay(1_000)
        }
    }
    return remaining
}

private fun remainingSeconds(remainingMs: Long): Int =
    if (remainingMs <= 0) 0 else ((remainingMs + 999) / 1_000).toInt()

private fun countdown(seconds: Int): String =
    "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

private fun permissionStatusLine(
    expiresAt: Long,
    remainingSeconds: Int,
    busy: Boolean,
    expired: Boolean,
): String = when {
    expired -> "已超时，主机将拒绝该操作"
    busy -> "正在发送决定…"
    expiresAt <= 0 -> "等待你的确认"
    else -> "${countdown(remainingSeconds)} 后自动拒绝 · 主机默认安全拒绝"
}

private fun questionStatusLine(
    expiresAt: Long,
    remainingSeconds: Int,
    busy: Boolean,
    expired: Boolean,
): String = when {
    expired -> "已超时，主机将跳过这次提问"
    busy -> "正在发送回答…"
    expiresAt <= 0 -> "等待你的回答"
    else -> "${countdown(remainingSeconds)} 后自动跳过 · 主机默认安全拒绝"
}

// -------------------------------------------------------------------- previews

private fun previewPermission(expired: Boolean) = PendingPermission(
    requestId = if (expired) "preview-expired" else "preview-live",
    toolName = "Bash",
    inputJson = """{"command":"rm -rf build && ./gradlew assembleDebug","description":"清理并构建调试包"}""",
    title = "Claude 想执行构建命令",
    description = "会在主机的工作区里运行构建脚本，并写入 build 目录。",
    expiresAt = if (expired) {
        System.currentTimeMillis() - 5_000
    } else {
        System.currentTimeMillis() + 118_000
    },
)

private val previewAskJson = """
    {
      "questions": [
        {
          "question": "选择要部署的环境？",
          "header": "部署",
          "multiSelect": false,
          "options": [
            {"label": "预发布", "description": "先验证再上线"},
            {"label": "生产", "description": "直接对外"}
          ]
        },
        {
          "question": "需要同时执行哪些检查？",
          "header": "检查",
          "multiSelect": true,
          "options": [
            {"label": "单元测试"},
            {"label": "静态分析"},
            {"label": "真机冒烟"}
          ]
        }
      ]
    }
""".trimIndent()

private fun previewAnswers() = listOf(
    AskAnswer(selected = setOf("预发布")),
    AskAnswer(
        selected = setOf("真机冒烟", "单元测试"),
        otherSelected = true,
        otherText = "再跑一次 lint",
    ),
)

@Preview(name = "权限卡 · 浅色", widthDp = 360, heightDp = 560, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "权限卡 · 深色", widthDp = 360, heightDp = 560, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PermissionCardPreview() {
    PreviewSurface {
        PermissionCard(
            permission = previewPermission(expired = false),
            onRespond = { _, _ -> },
        )
        PermissionCard(
            permission = previewPermission(expired = true),
            onRespond = { _, _ -> },
        )
    }
}

@Preview(name = "提问卡 · 浅色", widthDp = 360, heightDp = 760, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "提问卡 · 深色", widthDp = 360, heightDp = 760, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun QuestionCardPreview() {
    PreviewSurface {
        QuestionCard(
            permission = previewPermission(expired = false),
            input = AskUserQuestionInput.tryParse(previewAskJson),
            onSubmit = {},
            onSkip = {},
            initialAnswers = previewAnswers(),
        )
        QuestionCard(
            permission = previewPermission(expired = true),
            input = null,
            onSubmit = {},
            onSkip = {},
        )
    }
}

@Composable
private fun PreviewSurface(content: @Composable ColumnScope.() -> Unit) {
    ClaudroidTheme(themeMode = 0) {
        val colors = ClaudroidTheme.colors
        val spacing = ClaudroidTheme.spacing
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(spacing.md),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
                content = content,
            )
        }
    }
}
