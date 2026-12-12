package app.claudroid.ui.settings.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import app.claudroid.ui.components.glassSource
import app.claudroid.ui.components.pressFeedback
import app.claudroid.ui.components.quietClickable
import app.claudroid.ui.glass.GlassSurfaceStyle
import app.claudroid.ui.glass.LocalRootGlassBackdrop
import app.claudroid.ui.glass.claudroidBackground
import app.claudroid.ui.glass.glassSurface
import app.claudroid.ui.glass.rememberPageGlass
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.SettingsType

/**
 * Shared settings page frame.
 *
 * The page owns one scrollable column, the H1 and its intro, and the floating glass
 * back circle. The dropdown host also lives here: menus are composed as a sibling of
 * the sampled page rather than inside it, which keeps them out of the layer that the
 * glass samples and lets them anchor to their trigger in window coordinates.
 *
 * Every settings page has somewhere to go back to, so [onBack] is required: the root
 * exits settings, a detail page returns to the root, and a third-level page returns
 * to its parent. [trailing] is the one optional chrome action on the right.
 */
@Composable
fun SettingsScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    scrollState: ScrollState = rememberScrollState(),
    backLabel: String = "返回",
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val spacing = ClaudroidTheme.spacing
    val sizes = ClaudroidTheme.sizes
    val menuHost = rememberSettingsMenuHostState()
    val pageGlass = rememberPageGlass()

    Box(modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalRootGlassBackdrop provides pageGlass) {
            Box(
                Modifier
                    .fillMaxSize()
                    .glassSource(pageGlass)
                    .claudroidBackground(),
            ) {
                CompositionLocalProvider(LocalSettingsMenuHost provides menuHost) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .imePadding()
                            .verticalScroll(scrollState)
                            .navigationBarsPadding()
                            .padding(horizontal = sizes.settingsPageHorizontal),
                    ) {
                        // Leaves room for the floating chrome; the page still scrolls
                        // underneath it once the user starts reading.
                        Spacer(Modifier.height(sizes.settingsContentTopInset))
                        Text(
                            title,
                            style = SettingsType.h1,
                            color = colors.textPrimary,
                            modifier = Modifier
                                .padding(start = spacing.xxs)
                                .semantics { heading() },
                        )
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = SettingsType.intro,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(start = spacing.xxs, top = spacing.xs),
                            )
                        }
                        content()
                        Spacer(Modifier.height(sizes.settingsContentBottomInset))
                    }
                }
            }

            // Chrome lives outside the sampled content: the glass circle must not sample
            // itself, and the dropdown overlay must sit above the scrolling page.
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(
                        horizontal = sizes.topBarHorizontalPadding,
                        vertical = sizes.topBarVerticalPadding,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsBackButton(label = backLabel, onClick = onBack)
                Spacer(Modifier.weight(1f))
                trailing?.invoke()
            }

            menuHost.request?.let { request ->
                SettingsDropdownOverlay(
                    request = request,
                    onDismiss = { menuHost.dismiss() },
                )
            }
        }
    }
}

/** Only glass control on a settings page: the round back target. */
@Composable
private fun SettingsBackButton(
    label: String,
    onClick: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    // Same rule as the dropdown: glassSurface can swallow sizing in its own chain,
    // so the plain outer Box owns the 44dp geometry and the glass only fills it.
    Box(Modifier.size(sizes.chromeButton)) {
        Box(
            Modifier
                .fillMaxSize()
                .pressFeedback(shape = shapes.fullShape, dragMorph = true)
                .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape)
                .quietClickable(onClick = onClick)
                .semantics {
                    role = Role.Button
                    contentDescription = label
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Back,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(sizes.chromeIcon),
            )
        }
    }
}
