package app.claudroid.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The drag morph must keep the axis it started on. Recomputing the dominant axis each
 * frame flipped the deformation when the finger crossed the diagonal, which read as a
 * sudden jump; the latched axis and the velocity/origin helpers are pure and pinned
 * here so that regression cannot come back unnoticed.
 */
class PressFeedbackTest {

    private val maxDrag = 100f

    @Test
    fun `horizontal latch keeps stretching x even near the diagonal`() {
        val target = dragMorphTarget(
            delta = Offset(40f, 39f),
            maxDragPx = maxDrag,
            horizontal = true,
        )

        assertTrue(target.scaleX > 0f)
        assertTrue(target.scaleY < 0f)
        assertEquals(-target.scaleX * 0.65f, target.scaleY, 0.0001f)
    }

    @Test
    fun `vertical latch keeps stretching y even near the diagonal`() {
        val target = dragMorphTarget(
            delta = Offset(39f, 40f),
            maxDragPx = maxDrag,
            horizontal = false,
        )

        assertTrue(target.scaleY > 0f)
        assertTrue(target.scaleX < 0f)
        assertEquals(-target.scaleY * 0.65f, target.scaleX, 0.0001f)
    }

    @Test
    fun `direction follows the drag sign`() {
        val right = dragMorphTarget(Offset(30f, 0f), maxDrag, horizontal = true)
        val left = dragMorphTarget(Offset(-30f, 0f), maxDrag, horizontal = true)

        assertTrue(right.scaleX > 0f)
        assertTrue(left.scaleX < 0f)
        assertEquals(abs(right.scaleX), abs(left.scaleX), 0.0001f)
    }

    @Test
    fun `stretch clamps at the configured maximum`() {
        val target = dragMorphTarget(Offset(1000f, 0f), maxDrag, horizontal = true)

        assertEquals(0.15f, target.scaleX, 0.0001f)
        assertEquals(-0.15f * 0.65f, target.scaleY, 0.0001f)
    }

    @Test
    fun `zero or negative drag range yields no deformation`() {
        val zero = dragMorphTarget(Offset(50f, 50f), maxDragPx = 0f)
        val negative = dragMorphTarget(Offset(50f, 50f), maxDragPx = -10f)

        assertEquals(DragMorphTarget(0f, 0f), zero)
        assertEquals(DragMorphTarget(0f, 0f), negative)
    }

    @Test
    fun `origin sits on the edge opposite the stretch`() {
        val right = dragMorphOrigin(DragMorphTarget(scaleX = 0.1f, scaleY = -0.05f))
        val left = dragMorphOrigin(DragMorphTarget(scaleX = -0.1f, scaleY = -0.05f))
        val down = dragMorphOrigin(DragMorphTarget(scaleX = -0.05f, scaleY = 0.1f))
        val up = dragMorphOrigin(DragMorphTarget(scaleX = -0.05f, scaleY = -0.1f))

        assertEquals(TransformOrigin(0f, 0.5f), right)
        assertEquals(TransformOrigin(1f, 0.5f), left)
        assertEquals(TransformOrigin(0.5f, 0f), down)
        assertEquals(TransformOrigin(0.5f, 1f), up)
        assertEquals(TransformOrigin.Center, dragMorphOrigin(DragMorphTarget(0f, 0f)))
    }

    @Test
    fun `velocity uses the latched axis and clamps`() {
        val target = DragMorphTarget(scaleX = 0.1f, scaleY = -0.065f)
        val horizontal = dragMorphVelocity(
            velocity = Offset(5000f, 4000f),
            target = target,
            maxDragPx = maxDrag,
            horizontal = true,
        )
        val vertical = dragMorphVelocity(
            velocity = Offset(4000f, 5000f),
            target = target,
            maxDragPx = maxDrag,
            horizontal = false,
        )

        assertEquals(6f, horizontal.x, 0.0001f)
        assertEquals(-6f * 0.65f, horizontal.y, 0.0001f)
        assertEquals(6f, vertical.y, 0.0001f)
        assertEquals(-6f * 0.65f, vertical.x, 0.0001f)
    }
}
