package app.claudroid.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The picker has to start as the real value button, whatever its width, and grow into
 * the card. These tests pin the two endpoints, the width adaptation and the radius
 * clamp that keeps an overshooting spring from drawing an impossible corner.
 */
class PickerMorphTest {

    private val button = PickerRect(left = 100f, top = 400f, width = 220f, height = 46f)
    private val card = PickerRect(left = 60f, top = 300f, width = 300f, height = 420f)

    @Test
    fun `starts exactly as the measured button`() {
        val frame = platterMorph(
            anchor = button,
            card = card,
            progress = 0f,
            cardRadius = 28f,
            corners = 0f,
            anchorRadius = 16f,
        )

        assertEquals(button.left, frame.left, 0.001f)
        assertEquals(button.top, frame.top, 0.001f)
        assertEquals(button.width, frame.width, 0.001f)
        assertEquals(button.height, frame.height, 0.001f)
        assertEquals(16f, frame.cornerRadius, 0.001f)
    }

    @Test
    fun `short and long buttons each start at their own width`() {
        val short = PickerRect(left = 10f, top = 20f, width = 88f, height = 46f)
        val long = PickerRect(left = 10f, top = 20f, width = 260f, height = 46f)

        val shortStart = platterMorph(short, card, progress = 0f, cardRadius = 28f, corners = 0f)
        val longStart = platterMorph(long, card, progress = 0f, cardRadius = 28f, corners = 0f)

        assertEquals(88f, shortStart.width, 0.001f)
        assertEquals(260f, longStart.width, 0.001f)
        // The default start radius is the button's own capsule, not a fixed circle.
        assertEquals(23f, shortStart.cornerRadius, 0.001f)
        assertEquals(23f, longStart.cornerRadius, 0.001f)
    }

    @Test
    fun `ends exactly as the card`() {
        val frame = platterMorph(
            anchor = button,
            card = card,
            progress = 1f,
            cardRadius = 28f,
            corners = 1f,
            anchorRadius = 16f,
        )

        assertEquals(card.left, frame.left, 0.001f)
        assertEquals(card.top, frame.top, 0.001f)
        assertEquals(card.width, frame.width, 0.001f)
        assertEquals(card.height, frame.height, 0.001f)
        assertEquals(28f, frame.cornerRadius, 0.001f)
    }

    @Test
    fun `width and centre interpolate separately`() {
        val frame = platterMorph(
            anchor = button,
            card = card,
            progress = 0.5f,
            cardRadius = 28f,
            corners = 0.5f,
            anchorRadius = 16f,
        )

        assertEquals((button.width + card.width) / 2f, frame.width, 0.001f)
        assertEquals((button.height + card.height) / 2f, frame.height, 0.001f)
        assertEquals((button.centerX + card.centerX) / 2f, frame.centerX, 0.001f)
        assertEquals((button.centerY + card.centerY) / 2f, frame.centerY, 0.001f)
    }

    @Test
    fun `overshooting springs stay inside the card radius and capsule`() {
        // Opening uses a spring that can pass 1. The corner curve is clamped to its
        // endpoint, so an overshoot cannot square the panel past the card radius.
        val frame = platterMorph(
            anchor = button,
            card = card,
            progress = 1.08f,
            cardRadius = 28f,
            corners = 1.2f,
            anchorRadius = 16f,
        )

        assertEquals(28f, frame.cornerRadius, 0.001f)
        val capsule = minOf(frame.width, frame.height) / 2f
        assertTrue(frame.cornerRadius <= capsule)
    }

    @Test
    fun `radius stays inside the capsule for a very wide flat card`() {
        val flat = PickerRect(left = 0f, top = 0f, width = 320f, height = 60f)
        val frame = platterMorph(button, flat, progress = 1f, cardRadius = 40f, corners = 1f)

        assertEquals(30f, frame.cornerRadius, 0.001f)
    }
}
