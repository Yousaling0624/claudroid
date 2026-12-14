package app.claudroid.ui.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.claudroid.ui.components.pressFeedback
import app.claudroid.ui.components.quietClickable
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.SettingsType

/**
 * The solid hairline used by cards, fields and dropdown triggers.
 *
 * Delegates to [ClaudroidColors.solidBorder], the shared role for opaque surfaces;
 * `glassBorder` alone is a rim light for translucent material and reads as a white
 * frame on a card in dark mode.
 */
@Composable
internal fun settingsBorderColor(): Color = ClaudroidTheme.colors.solidBorder

/**
 * One labelled group of settings. The eyebrow lives above the card instead of inside
 * it, so the page scans as a short list of subjects rather than one long form.
 */
@Composable
fun SettingsSection(
    title: String,
    description: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val spacing = ClaudroidTheme.spacing
    Column(modifier.fillMaxWidth().padding(top = spacing.lg)) {
        Text(
            title,
            style = SettingsType.eyebrow,
            color = colors.textTertiary,
            modifier = Modifier.padding(start = spacing.xxs),
        )
        if (description != null) {
            Text(
                description,
                style = SettingsType.rowSubtitle,
                // Secondary, not tertiary: helper copy must stay above 4.5:1 even on
                // the dark card surface, and tertiary sits at the edge of that.
                color = colors.textSecondary,
                modifier = Modifier.padding(start = spacing.xxs, top = spacing.xxs),
            )
        }
        Spacer(Modifier.height(spacing.sm))
        content()
    }
}

/**
 * Solid paper card for settings rows and fields.
 *
 * Rows never draw their own separators: the card measures its direct children and
 * draws one hairline between each pair. Callers must therefore emit rows/fields as
 * direct children instead of wrapping the whole card content in a Column; a single
 * child simply has no divider.
 */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val shapes = ClaudroidTheme.shapes
    val dividerYs = remember { mutableStateListOf<Float>() }
    val dividerColor = settingsBorderColor()
    Layout(
        content = content,
        modifier = modifier
            .fillMaxWidth()
            .clip(shapes.mediumShape)
            .background(colors.surface)
            .border(sizes.hairline, settingsBorderColor(), shapes.mediumShape)
            .padding(horizontal = spacing.sm, vertical = spacing.xxs)
            .drawWithContent {
                drawContent()
                val stroke = sizes.hairline.toPx()
                dividerYs.forEach { y ->
                    drawLine(
                        color = dividerColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = stroke,
                    )
                }
            },
    ) { measurables, constraints ->
        // Dividers are derived from the actual measured rows, so a taller two-line
        // subtitle moves the line instead of leaving it at a guessed height.
        dividerYs.clear()
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(childConstraints) }
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            placeables.maxOfOrNull { it.width } ?: 0
        }
        val height = placeables.sumOf { it.height }
        layout(width, height) {
            var y = 0
            placeables.forEachIndexed { index, placeable ->
                placeable.placeRelative(0, y)
                y += placeable.height
                if (index != placeables.lastIndex) dividerYs.add(y.toFloat())
            }
        }
    }
}

/**
 * A settings row: leading glyph tile, title/subtitle, and one of a trailing control,
 * a value or a chevron. The whole row is the touch target; rows without [onClick] are
 * read-only information and carry no button semantics.
 *
 * [subtitleMaxLines] defaults to the two-line cap used by ordinary rows; a page that
 * explains a choice in the subtitle can raise it instead of clipping the copy.
 *
 * [selected] turns the row into a radio option for TalkBack: a plain button reading
 * "已选择" only through its icon loses the group semantic a choice list needs.
 */
@Composable
fun SettingsItem(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    value: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    subtitleMaxLines: Int = 2,
    selected: Boolean? = null,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val shapes = ClaudroidTheme.shapes
    val rowAction = onClick
    val clickable = rowAction != null && enabled
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = sizes.settingsRowMinHeight)
            .then(if (clickable) Modifier.pressFeedback(shape = shapes.smallShape) else Modifier)
            .clip(shapes.smallShape)
            .then(
                if (rowAction != null) {
                    Modifier.quietClickable(enabled = enabled, onClick = rowAction)
                } else {
                    Modifier
                }
            )
            .semantics {
                if (rowAction != null) {
                    if (selected != null) {
                        role = Role.RadioButton
                        this.selected = selected
                    } else {
                        role = Role.Button
                    }
                    if (!enabled) disabled()
                }
            }
            .padding(vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                Modifier
                    .size(sizes.settingsIconTile)
                    .clip(shapes.smallShape)
                    .background(colors.surfaceRaised),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = when {
                        !enabled -> colors.textTertiary
                        destructive -> colors.danger
                        else -> colors.textSecondary
                    },
                    modifier = Modifier.size(sizes.settingsIconGlyph),
                )
            }
            Spacer(Modifier.width(spacing.sm))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = SettingsType.rowTitle,
                color = when {
                    !enabled -> colors.textTertiary
                    destructive -> colors.danger
                    else -> colors.textPrimary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = SettingsType.rowSubtitle,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = spacing.xxs),
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        when {
            trailing != null -> {
                Spacer(Modifier.width(spacing.sm))
                trailing()
            }
            value != null -> {
                Spacer(Modifier.width(spacing.sm))
                Text(
                    value,
                    style = SettingsType.value,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = sizes.settingsValueMaxWidth),
                )
            }
            rowAction != null -> {
                Spacer(Modifier.width(spacing.sm))
                Icon(
                    AppIcons.ChevronRight,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(sizes.settingsChevron),
                )
            }
        }
    }
}

/** Tone of a [SettingsNote]; the fill and border are derived from it. */
enum class SettingsNoteTone { Neutral, Success, Danger }

/**
 * Inline feedback under a field or action. Success never becomes body text: the token
 * contract reserves `success` for dots and borders, so a success note keeps secondary
 * text and only tints its own fill and rim.
 */
@Composable
fun SettingsNote(
    text: String,
    modifier: Modifier = Modifier,
    tone: SettingsNoteTone = SettingsNoteTone.Neutral,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val shapes = ClaudroidTheme.shapes
    val toneColor = when (tone) {
        SettingsNoteTone.Neutral -> colors.textSecondary
        SettingsNoteTone.Success -> colors.success
        SettingsNoteTone.Danger -> colors.danger
    }
    val textColor = when (tone) {
        SettingsNoteTone.Danger -> colors.danger
        else -> colors.textSecondary
    }
    val fill = when (tone) {
        SettingsNoteTone.Neutral -> colors.surfaceRaised
        else -> toneColor.copy(alpha = 0.07f)
    }
    val border = when (tone) {
        SettingsNoteTone.Neutral -> settingsBorderColor()
        else -> toneColor.copy(alpha = 0.28f)
    }
    Box(
        modifier
            .fillMaxWidth()
            .padding(vertical = spacing.xs)
            .clip(shapes.smallShape)
            .background(fill)
            .border(sizes.hairline, border, shapes.smallShape)
            .padding(horizontal = spacing.sm, vertical = spacing.xs),
    ) {
        Text(text, style = SettingsType.rowSubtitle, color = textColor)
    }
}
