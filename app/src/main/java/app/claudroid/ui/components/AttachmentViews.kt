package app.claudroid.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.claudroid.core.AttachmentRefs
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.AppType
import app.claudroid.ui.theme.ClaudroidTheme
import coil.compose.SubcomposeAsyncImage
import java.io.File

/**
 * One attachment as the UI sees it: the workspace-relative ref keeps the wire format,
 * while [file] is the resolved local copy used for the thumbnail. A restored or remote
 * session may reference a file that is not on this phone; [file] is then null and the
 * tile falls back to a name chip instead of guessing.
 */
data class AttachmentItem(
    val ref: String,
    val name: String,
    val file: File?,
    val isImage: Boolean,
)

fun resolveAttachments(workspace: File, refs: List<String>): List<AttachmentItem> =
    refs.map { ref ->
        val name = ref.substringAfterLast('/')
        AttachmentItem(
            ref = ref,
            name = name,
            file = AttachmentRefs.resolve(workspace, ref),
            isImage = AttachmentRefs.isImage(name),
        )
    }

/**
 * Picked attachments above the composer field. Images read as thumbnails; anything
 * else as a filename chip. The row scrolls sideways instead of pushing the send
 * button or the text field, which matters on a phone keyboard layout.
 */
@Composable
fun ComposerAttachmentTray(
    attachments: List<AttachmentItem>,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = ClaudroidTheme.spacing
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        attachments.forEach { item ->
            Box {
                AttachmentTile(item, ClaudroidTheme.sizes.attachmentTile)
                RemoveBadge(
                    name = item.name,
                    onRemove = { onRemove(item.ref) },
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }
    }
}

/** Attachments inside a sent user bubble; the message text is parsed back into these. */
@Composable
fun MessageAttachmentRow(
    attachments: List<AttachmentItem>,
    modifier: Modifier = Modifier,
) {
    val spacing = ClaudroidTheme.spacing
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        attachments.chunked(ATTACHMENTS_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                row.forEach { item ->
                    AttachmentTile(item, ClaudroidTheme.sizes.messageAttachmentTile)
                }
            }
        }
    }
}

@Composable
private fun AttachmentTile(item: AttachmentItem, tileSize: Dp) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val shape = shapes.smallShape
    var viewerOpen by remember(item.ref) { mutableStateOf(false) }

    if (item.isImage && item.file != null) {
        Box(
            Modifier
                .size(tileSize)
                .clip(shape)
                .background(colors.surfaceRaised)
                .border(ClaudroidTheme.sizes.hairline, colors.solidBorder, shape)
                .clickable { viewerOpen = true },
        ) {
            SubcomposeAsyncImage(
                model = item.file,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {},
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            AppIcons.Image,
                            contentDescription = null,
                            tint = colors.textTertiary,
                            modifier = Modifier.size(ClaudroidTheme.sizes.attachmentTileIcon),
                        )
                    }
                },
            )
        }
        if (viewerOpen) {
            AttachmentImageDialog(
                file = item.file,
                name = item.name,
                onDismiss = { viewerOpen = false },
            )
        }
    } else {
        FileAttachmentChip(
            item = item,
            shape = shape,
            modifier = Modifier
                .height(tileSize)
                .widthIn(max = ClaudroidTheme.sizes.attachmentFileMaxWidth),
        )
    }
}

@Composable
private fun FileAttachmentChip(item: AttachmentItem, shape: Shape, modifier: Modifier = Modifier) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    Row(
        modifier
            .clip(shape)
            .background(colors.surfaceRaised)
            .border(sizes.hairline, colors.solidBorder, shape)
            .padding(start = ClaudroidTheme.spacing.xs, end = sizes.attachmentRemove),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ClaudroidTheme.spacing.xxs),
    ) {
        Icon(
            if (item.isImage) AppIcons.Image else AppIcons.File,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(sizes.attachmentTileIcon),
        )
        Text(
            item.name,
            style = AppType.captionTight,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RemoveBadge(name: String, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val shapes = ClaudroidTheme.shapes
    Box(
        modifier
            .padding(sizes.attachmentRemoveInset)
            .size(sizes.attachmentRemove)
            .clip(shapes.fullShape)
            .background(colors.background)
            .border(sizes.hairline, colors.solidBorder, shapes.fullShape)
            .clickable(onClick = onRemove),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            AppIcons.Close,
            contentDescription = "移除附件 $name",
            tint = colors.textPrimary,
            modifier = Modifier.size(sizes.attachmentRemoveIcon),
        )
    }
}

/** Tap-to-expand preview. Local files only; a missing copy stays a name chip. */
@Composable
private fun AttachmentImageDialog(file: File, name: String, onDismiss: () -> Unit) {
    val colors = ClaudroidTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.background.copy(alpha = 0.96f))
                .clickable(interactionSource = interaction, indication = null, onClick = onDismiss)
                .padding(ClaudroidTheme.spacing.md),
            contentAlignment = Alignment.Center,
        ) {
            SubcomposeAsyncImage(
                model = file,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                loading = {},
                error = {
                    Text(
                        "无法预览这张图片",
                        style = AppType.caption,
                        color = colors.textSecondary,
                    )
                },
            )
        }
    }
}

private const val ATTACHMENTS_PER_ROW = 3

@Preview(name = "附件预览 · 浅色", widthDp = 360, heightDp = 140, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "附件预览 · 深色", widthDp = 360, heightDp = 140, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AttachmentViewsPreview() {
    GlassPreviewHost(height = null) {
        Box(Modifier.fillMaxSize().padding(ClaudroidTheme.spacing.md)) {
            Column(verticalArrangement = Arrangement.spacedBy(ClaudroidTheme.spacing.xs)) {
                ComposerAttachmentTray(
                    attachments = listOf(
                        AttachmentItem("attachments/扫描.pdf", "扫描.pdf", null, isImage = false),
                        AttachmentItem("attachments/photo.jpg", "photo.jpg", null, isImage = true),
                    ),
                    onRemove = {},
                )
                MessageAttachmentRow(
                    attachments = listOf(
                        AttachmentItem("attachments/photo.jpg", "photo.jpg", null, isImage = true),
                        AttachmentItem("attachments/notes.txt", "notes.txt", null, isImage = false),
                    ),
                )
            }
        }
    }
}
