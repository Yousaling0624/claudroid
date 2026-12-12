package app.claudroid.ui.text

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow

/**
 * Keeps both ends of [text] and elides the middle, at most [maxChars] characters.
 *
 * Model ids differ at their tail (`…-20251101`) while the family name at the head is
 * what users scan for, so a plain end ellipsis is the wrong cut for the pill. Pure so
 * the boundary behaviour is unit-tested; [MiddleEllipsisText] supplies the pixel-aware
 * budget.
 */
fun middleEllipsis(text: String, maxChars: Int, ellipsis: String = "…"): String {
    if (maxChars <= 0) return ""
    if (text.length <= maxChars) return text
    if (maxChars <= ellipsis.length) return ellipsis.take(maxChars)
    val keep = maxChars - ellipsis.length
    val head = (keep + 1) / 2
    val tail = keep - head
    val prefix = text.take(head).trimEnd()
    val suffix = if (tail == 0) "" else text.takeLast(tail).trimStart()
    return prefix + ellipsis + suffix
}

/**
 * One-line text that shows the full string while it fits and middle-ellipsises it once
 * the measured width runs out.
 *
 * A plain `Text(overflow = Ellipsis)` always cuts the tail, which hides the model
 * revision. This measures candidates with [TextMeasurer] instead of reacting to
 * `onTextLayout` (that would feed the measured result back into composition and flicker
 * for a frame). Call it inside a bounded-width slot, e.g. a pill's remaining width.
 */
@Composable
fun MiddleEllipsisText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val maxWidthPx = with(LocalDensity.current) { maxWidth.toPx() }.toInt()
        val display = remember(text, style, maxWidthPx) {
            fitMiddleEllipsis(text, style, measurer, maxWidthPx)
        }
        Text(
            text = display,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

/**
 * Largest middle-ellipsised prefix/suffix pair that fits [maxWidthPx], found by binary
 * search over the character budget. Measuring the full text first keeps every short
 * label on the fast path with a single measurement.
 */
private fun fitMiddleEllipsis(
    text: String,
    style: TextStyle,
    measurer: TextMeasurer,
    maxWidthPx: Int,
): String {
    if (maxWidthPx <= 0 || text.isEmpty()) return text
    fun widthOf(value: String): Int = measurer.measure(
        text = AnnotatedString(value),
        style = style,
        maxLines = 1,
        softWrap = false,
    ).size.width

    if (widthOf(text) <= maxWidthPx) return text

    var low = 1
    var high = text.length
    var best = middleEllipsis(text, 1)
    while (low <= high) {
        val mid = (low + high) ushr 1
        val candidate = middleEllipsis(text, mid)
        if (widthOf(candidate) <= maxWidthPx) {
            best = candidate
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return best
}
