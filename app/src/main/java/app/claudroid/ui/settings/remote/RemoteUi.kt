package app.claudroid.ui.settings.remote

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import app.claudroid.remote.RemoteHostProfile
import app.claudroid.remote.RemotePhase
import app.claudroid.remote.RemoteTunnelStatus
import app.claudroid.ui.components.GlassScrim
import app.claudroid.ui.components.GlassState
import app.claudroid.ui.components.GhostButton
import app.claudroid.ui.components.PrimaryButton
import app.claudroid.ui.components.SettingsGlassDialog
import app.claudroid.ui.components.pressFeedback
import app.claudroid.ui.components.quietClickable
import app.claudroid.ui.glass.GlassScrimBlur
import app.claudroid.ui.glass.GlassSurfaceStyle
import app.claudroid.ui.glass.LocalRootGlassBackdrop
import app.claudroid.ui.glass.glassSurface
import app.claudroid.ui.host.remotePhaseLabel
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.SettingsType

/** Shared state for a temporary inline result note under a remote-host page section. */
internal data class RemoteNotice(
    val text: String,
    val tone: Tone = Tone.Neutral,
) {
    enum class Tone { Neutral, Success, Danger }
}

/** The label every remote page uses; the daemon's host name is the fallback. */
internal fun remoteHostDisplayName(host: RemoteHostProfile): String {
    val name = host.name.trim()
    if (name.isNotEmpty()) return name
    val hostName = host.hostName.trim()
    return hostName.ifEmpty { host.baseUrl }
}

/** Status dot colors follow the existing semantic mapping, expressed in new tokens. */
@Composable
internal fun remotePhaseColor(phase: RemotePhase): Color = when (phase) {
    RemotePhase.ONLINE -> ClaudroidTheme.colors.success
    RemotePhase.CONNECTING -> ClaudroidTheme.colors.accent
    RemotePhase.ERROR -> ClaudroidTheme.colors.danger
    RemotePhase.OFFLINE -> ClaudroidTheme.colors.textTertiary
}

@Composable
internal fun RemotePhaseLine(
    phase: RemotePhase,
    modifier: Modifier = Modifier,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(sizes.engineDot)
                .clip(CircleShape)
                .background(remotePhaseColor(phase)),
        )
        Spacer(Modifier.width(spacing.xxs))
        Text(remotePhaseLabel(phase), style = SettingsType.rowSubtitle, color = colors.textSecondary)
    }
}

/** Compact text action used inside SettingsItem trailing slots and sheet headers. */
@Composable
internal fun RemoteTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    Box(
        modifier
            .heightIn(min = sizes.chromeButton)
            .pressFeedback(enabled = enabled, shape = shapes.fullShape)
            .clip(shapes.fullShape)
            .quietClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = SettingsType.value,
            color = when {
                !enabled -> colors.textTertiary
                destructive -> colors.danger
                else -> colors.accent
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Human label for the daemon's tunnel mode. */
internal fun remoteTunnelModeLabel(tunnel: RemoteTunnelStatus): String = when (tunnel.mode) {
    "quick" -> "临时隧道"
    "named" -> "固定隧道"
    "external" -> "外部隧道"
    else -> "未开启"
}

/**
 * In-window bottom sheet for remote flows.
 *
 * A Dialog or ModalBottomSheet gets its own window, where the Backdrop library cannot
 * sample the settings page. This overlay stays in the page window and only uses the
 * Popup glass material. The outer plain boxes own every size/offset/measure job, per
 * the glass layout rule; the glass node itself only fills and draws.
 */
@Composable
internal fun RemoteSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    BackHandler(onBack = onDismiss)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val sheetMaxHeight = maxHeight * sizes.pickerMaxHeightFraction
        // The scrim is a real Gaussian blur of the page, not a flat wash: a modal
        // sheet should read as glass over the content, the same way
        // SettingsGlassDialog treats the page behind a confirm. Dark mode's
        // textPrimary is warm white, so GlassScrim dims with canvas instead and
        // never lifts the page to gray. Below API 31 (no RenderEffect) it degrades
        // to that same translucent canvas wash.
        GlassScrim(
            frostedState = LocalRootGlassBackdrop.current,
            onTap = onDismiss,
            modifier = Modifier.fillMaxSize(),
            blurRadius = GlassScrimBlur,
            tintAlpha = 0.20f,
            dimAlpha = 0.12f,
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = spacing.xs, vertical = spacing.xs)
                .heightIn(max = sheetMaxHeight),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .glassSurface(GlassSurfaceStyle.Panel, shapes.largeShape)
                    // The sheet is glass itself; taps inside must not reach the scrim.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(horizontal = spacing.md, vertical = spacing.sm),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            title,
                            style = SettingsType.h2,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = SettingsType.rowSubtitle,
                                color = colors.textTertiary,
                                modifier = Modifier.padding(top = spacing.xxs),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(spacing.xs))
                    RemoteTextAction("关闭", onDismiss)
                }
                Spacer(Modifier.height(spacing.xs))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    content = content,
                )
            }
        }
    }
}

/**
 * Two-action confirmation. Reuses the in-window settings dialog so the page behind it
 * keeps its blur and the system back key dismisses only the dialog.
 */
@Composable
internal fun RemoteConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    frostedState: GlassState?,
    destructive: Boolean = false,
) {
    val spacing = ClaudroidTheme.spacing
    SettingsGlassDialog(
        title = title,
        message = message,
        onDismiss = onDismiss,
        frostedState = frostedState,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GhostButton("取消", onDismiss)
            Spacer(Modifier.width(spacing.xs))
            PrimaryButton(confirmLabel, onConfirm, destructive = destructive)
        }
    }
}
