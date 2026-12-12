package app.claudroid.ui.settings.components

/**
 * Case-insensitive substring filter for the engine log viewer. A blank query returns the
 * input untouched, including blank lines, so the viewer mirrors the log exactly until the
 * user starts filtering. The whole query is one needle (no keyword splitting), matching
 * the Flutter `filterLogLines` helper.
 */
internal fun filterLogLines(lines: List<String>, query: String): List<String> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return lines
    return lines.filter { it.lowercase().contains(needle) }
}
