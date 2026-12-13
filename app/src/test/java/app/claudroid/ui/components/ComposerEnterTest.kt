package app.claudroid.ui.components

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Enter-to-send is a small state table, but it has two easy-to-regress edges:
 * Shift+Enter must still insert a newline, and the slash palette must swallow Enter
 * instead of sending a half-typed command to the model.
 */
class ComposerEnterTest {

    private fun action(
        key: Key = Key.Enter,
        type: KeyEventType = KeyEventType.KeyDown,
        shiftPressed: Boolean = false,
        canSend: Boolean = true,
        paletteOpen: Boolean = false,
    ) = composerEnterAction(
        key = key,
        type = type,
        shiftPressed = shiftPressed,
        canSend = canSend,
        paletteOpen = paletteOpen,
    )

    @Test
    fun `enter sends a ready draft`() {
        assertEquals(ComposerEnterAction.Send, action())
    }

    @Test
    fun `numpad enter also sends`() {
        assertEquals(ComposerEnterAction.Send, action(key = Key.NumPadEnter))
    }

    @Test
    fun `shift enter keeps the newline`() {
        assertEquals(ComposerEnterAction.PassThrough, action(shiftPressed = true))
    }

    @Test
    fun `key up passes through`() {
        assertEquals(ComposerEnterAction.PassThrough, action(type = KeyEventType.KeyUp))
    }

    @Test
    fun `other keys pass through`() {
        assertEquals(ComposerEnterAction.PassThrough, action(key = Key.A))
    }

    @Test
    fun `empty composer consumes enter instead of inserting a blank line`() {
        assertEquals(ComposerEnterAction.Consume, action(canSend = false))
    }

    @Test
    fun `slash palette swallows enter even with a draft`() {
        assertEquals(ComposerEnterAction.Consume, action(paletteOpen = true))
    }

    @Test
    fun `shift enter still passes through while the palette is open`() {
        assertEquals(
            ComposerEnterAction.PassThrough,
            action(paletteOpen = true, shiftPressed = true),
        )
    }
}
