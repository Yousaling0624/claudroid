package app.claudroid.ui.chat

import androidx.compose.ui.graphics.vector.ImageVector
import app.claudroid.chat.ToolPresentation
import app.claudroid.chat.ToolVisual
import app.claudroid.ui.theme.AppIcons

/**
 * Tool-family icon for the chat cards. The mapping lives here rather than in
 * [ToolPresentation] because the pure chat layer must not depend on Compose.
 */
fun ToolPresentation.icon(name: String): ImageVector = when (visual(name)) {
    ToolVisual.TERMINAL -> AppIcons.Terminal
    ToolVisual.READ -> AppIcons.ReadFile
    ToolVisual.WRITE -> AppIcons.WriteFile
    ToolVisual.GLOBE -> AppIcons.Globe
    ToolVisual.SEARCH -> AppIcons.Search
    ToolVisual.AGENTS -> AppIcons.Agents
    ToolVisual.CHECKLIST -> AppIcons.Checklist
    ToolVisual.PLUG -> AppIcons.Plug
    ToolVisual.WRENCH -> AppIcons.Wrench
    ToolVisual.SPARKLE -> AppIcons.Sparkle
    ToolVisual.GENERIC -> AppIcons.Tool
}
