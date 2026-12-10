package app.claudroid.ui.components

import kotlin.math.min

/**
 * Geometry for the settings picker's anchored expansion, in overlay-local pixels.
 *
 * The panel is laid out once at its final rect. Opening draws it as a platter that
 * starts as the value button itself — same width, height and corner radius — and
 * grows into the final card while a second, softer spring squares off its corners.
 * Because the start silhouette is the real button, the morph adapts to any button
 * length instead of starting from a fixed-size bubble. Closing runs the same curve
 * backwards, so the panel retracts into the control that opened it.
 *
 * No Compose or Android types here: the interpolation and edge cases are pinned down
 * by [PickerMorphTest] on the JVM.
 */

/** A rounded silhouette shared by the button, the platter and the final card. */
internal interface MorphSilhouette {
    val left: Float
    val top: Float
    val width: Float
    val height: Float
    val cornerRadius: Float
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f
}

/** The visible platter at one instant. */
internal data class PlatterMorph(
    override val left: Float,
    override val top: Float,
    override val width: Float,
    override val height: Float,
    override val cornerRadius: Float,
) : MorphSilhouette

/**
 * The platter silhouette at [progress].
 *
 * At zero it is exactly [anchor]: the value button that opened the picker. At one it
 * is exactly [card]. Width, height and centre are interpolated separately, so the
 * button stretches into the panel instead of uniformly scaling a finished card.
 * [corners] is the delayed corner curve: zero keeps the button's own radius, one
 * reaches the card's radius. All values may overshoot slightly with the opening
 * spring; the radius is clamped to the current capsule so an overshoot cannot draw
 * a radius larger than half the shortest side.
 */
internal fun platterMorph(
    anchor: PickerRect,
    card: PickerRect,
    progress: Float,
    cardRadius: Float,
    corners: Float,
    anchorRadius: Float = min(anchor.height, anchor.width) / 2f,
): PlatterMorph {
    val width = lerp(anchor.width, card.width, progress).coerceAtLeast(0f)
    val height = lerp(anchor.height, card.height, progress).coerceAtLeast(0f)
    val centerX = lerp(anchor.centerX, card.centerX, progress)
    val centerY = lerp(anchor.centerY, card.centerY, progress)
    val capsule = min(width, height) / 2f
    val startRadius = min(anchorRadius.coerceAtLeast(0f), capsule)
    val radius = lerp(startRadius, cardRadius.coerceAtLeast(0f), corners.coerceIn(0f, 1f))
        .coerceIn(0f, capsule)
    return PlatterMorph(centerX - width / 2f, centerY - height / 2f, width, height, radius)
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
