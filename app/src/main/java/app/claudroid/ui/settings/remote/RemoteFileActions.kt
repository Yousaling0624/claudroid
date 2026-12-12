package app.claudroid.ui.settings.remote

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.claudroid.core.WorkspaceEntry
import app.claudroid.core.WorkspaceFiles
import java.io.File

/**
 * Reuses the workspace browser's MIME vocabulary and FileProvider authority for
 * files downloaded from a remote host. The workspace's own open/share helpers are
 * private to WorkspaceScreen; this is the smallest shared surface both can back.
 */
private fun remoteFileUri(context: Context, file: File) =
    FileProvider.getUriForFile(context, "${context.packageName}.files", file)

internal fun openRemoteFile(context: Context, entry: WorkspaceEntry): Result<Unit> = runCatching {
    val uri = remoteFileUri(context, entry.file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, WorkspaceFiles.mimeOf(entry))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(intent)
}

internal fun shareRemoteFile(context: Context, entry: WorkspaceEntry): Result<Unit> = runCatching {
    val uri = remoteFileUri(context, entry.file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = WorkspaceFiles.mimeOf(entry)
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享 ${entry.name}"))
}
