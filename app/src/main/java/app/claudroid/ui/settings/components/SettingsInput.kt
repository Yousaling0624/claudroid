package app.claudroid.ui.settings.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import app.claudroid.ui.components.Motion
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.LocalReduceMotion
import app.claudroid.ui.theme.SettingsType

/**
 * Shared label + field + helper frame. Both the input and the dropdown build on it so
 * a trigger and a text field always share width, height and vertical rhythm.
 */
@Composable
internal fun SettingsFieldShell(
    label: String,
    borderColor: Color,
    modifier: Modifier = Modifier,
    helper: String? = null,
    error: String? = null,
    minHeight: Dp = ClaudroidTheme.sizes.settingsFieldMinHeight,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    shellModifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val shapes = ClaudroidTheme.shapes
    Column(modifier.fillMaxWidth().padding(vertical = spacing.xs)) {
        Text(label, style = SettingsType.fieldLabel, color = colors.textTertiary)
        Spacer(Modifier.height(sizes.settingsFieldLabelGap))
        Row(
            shellModifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .clip(shapes.smallShape)
                .background(colors.surfaceRaised)
                .border(sizes.hairline, borderColor, shapes.smallShape)
                .padding(
                    horizontal = sizes.settingsFieldHorizontal,
                    vertical = spacing.sm,
                ),
            verticalAlignment = verticalAlignment,
            content = content,
        )
        val shownError = error?.takeIf { it.isNotBlank() }
        val message = shownError ?: helper?.takeIf { it.isNotBlank() }
        if (message != null) {
            Text(
                message,
                style = SettingsType.rowSubtitle,
                color = if (shownError != null) colors.danger else colors.textTertiary,
                modifier = Modifier.padding(top = spacing.xxs),
            )
        }
    }
}

/**
 * Solid, token-only text field. Material's OutlinedTextField is avoided on purpose: it
 * brings its own colour roles, content padding and label animation, none of which match
 * the paper language. The local buffer keeps fast typing ahead of the DataStore write;
 * external values are adopted only while the field is idle.
 */
@Composable
fun SettingsInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    helper: String? = null,
    error: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val reduceMotion = LocalReduceMotion.current
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(value) }
    var committed by remember { mutableStateOf(value) }
    LaunchedEffect(value, focused) {
        if (!focused && value != committed) {
            text = value
            committed = value
        }
    }
    val borderColor by animateColorAsState(
        targetValue = when {
            !error.isNullOrBlank() -> colors.danger
            focused -> colors.accent
            else -> settingsBorderColor()
        },
        animationSpec = tween(
            if (reduceMotion) 0 else Motion.FAST,
            easing = Motion.EaseChrome,
        ),
        label = "settings-input-border",
    )
    val textStyle = SettingsType.value.copy(
        color = if (enabled) colors.textPrimary else colors.textTertiary,
    )
    SettingsFieldShell(
        label = label,
        borderColor = borderColor,
        modifier = modifier,
        helper = helper,
        error = error,
        minHeight = if (singleLine) {
            sizes.settingsFieldMinHeight
        } else {
            sizes.settingsFieldMultilineMinHeight
        },
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
    ) {
        Box(
            Modifier.weight(1f),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
        ) {
            if (text.isEmpty() && placeholder.isNotEmpty()) {
                Text(
                    placeholder,
                    style = textStyle.copy(color = colors.textTertiary),
                    maxLines = if (singleLine) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = text,
                onValueChange = { next ->
                    text = next
                    committed = next
                    onValueChange(next)
                },
                enabled = enabled,
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 6,
                textStyle = textStyle,
                cursorBrush = SolidColor(colors.accent),
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        if (trailingIcon != null) {
            Spacer(Modifier.width(spacing.xs))
            trailingIcon()
        }
    }
}
