package app.claudroid.ui.settings

import app.claudroid.ui.settings.components.SettingsMenuAnchor
import app.claudroid.ui.settings.components.placeSettingsMenu
import app.claudroid.ui.settings.components.shouldOpenAbove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The dropdown may only flip upwards when the content genuinely does not fit below:
 * an exact fit stays down, a flip is preferred when the upper side fits, and a menu
 * with no measured height never flips on the frame before layout.
 */
class SettingsDropdownTest {

    @Test
    fun `exact fit below stays down`() {
        assertFalse(shouldOpenAbove(spaceBelow = 320f, spaceAbove = 600f, desiredHeight = 320f))
    }

    @Test
    fun `one pixel short below flips up when the top fits`() {
        assertTrue(shouldOpenAbove(spaceBelow = 319f, spaceAbove = 600f, desiredHeight = 320f))
    }

    @Test
    fun `exact fit above flips up`() {
        assertTrue(shouldOpenAbove(spaceBelow = 319f, spaceAbove = 320f, desiredHeight = 320f))
    }

    @Test
    fun `when neither side fits the roomier side wins`() {
        assertTrue(shouldOpenAbove(spaceBelow = 120f, spaceAbove = 200f, desiredHeight = 320f))
        assertFalse(shouldOpenAbove(spaceBelow = 200f, spaceAbove = 120f, desiredHeight = 320f))
    }

    @Test
    fun `a tie on both cramped sides stays down`() {
        assertFalse(shouldOpenAbove(spaceBelow = 100f, spaceAbove = 100f, desiredHeight = 320f))
    }

    @Test
    fun `unmeasured menu always opens down`() {
        assertFalse(shouldOpenAbove(spaceBelow = 0f, spaceAbove = 0f, desiredHeight = 0f))
        assertFalse(shouldOpenAbove(spaceBelow = 500f, spaceAbove = 500f, desiredHeight = -1f))
    }

    @Test
    fun `opens below the trigger and keeps the trigger width`() {
        val placement = placeSettingsMenu(
            anchor = SettingsMenuAnchor(left = 100f, top = 500f, width = 220f, height = 52f),
            viewportWidth = 400f,
            safeTop = 24f,
            safeBottom = 800f,
            desiredHeight = 200f,
            gap = 6f,
            maxHeightFraction = 0.6f,
        )

        assertFalse(placement.opensUp)
        assertEquals(100f, placement.left, 0.001f)
        assertEquals(558f, placement.top, 0.001f)
        assertEquals(220f, placement.width, 0.001f)
        assertEquals(200f, placement.height, 0.001f)
    }

    @Test
    fun `flips above a trigger near the bottom edge`() {
        val placement = placeSettingsMenu(
            anchor = SettingsMenuAnchor(left = 40f, top = 600f, width = 300f, height = 52f),
            viewportWidth = 400f,
            safeTop = 24f,
            safeBottom = 700f,
            desiredHeight = 200f,
            gap = 6f,
            maxHeightFraction = 0.6f,
        )

        assertTrue(placement.opensUp)
        assertEquals(394f, placement.top, 0.001f)
        assertEquals(200f, placement.height, 0.001f)
    }

    @Test
    fun `clamps width and left edge into the viewport`() {
        val placement = placeSettingsMenu(
            anchor = SettingsMenuAnchor(left = 320f, top = 100f, width = 200f, height = 52f),
            viewportWidth = 400f,
            safeTop = 20f,
            safeBottom = 800f,
            desiredHeight = 120f,
            gap = 6f,
            maxHeightFraction = 0.6f,
        )

        assertEquals(200f, placement.width, 0.001f)
        assertEquals(200f, placement.left, 0.001f)
        assertEquals(158f, placement.top, 0.001f)
    }

    @Test
    fun `caps a tall menu at the configured fraction of the usable area`() {
        val placement = placeSettingsMenu(
            anchor = SettingsMenuAnchor(left = 20f, top = 200f, width = 300f, height = 52f),
            viewportWidth = 400f,
            safeTop = 100f,
            safeBottom = 700f,
            desiredHeight = 500f,
            gap = 6f,
            maxHeightFraction = 0.5f,
        )

        assertFalse(placement.opensUp)
        assertEquals(300f, placement.height, 0.001f)
        assertEquals(258f, placement.top, 0.001f)
    }

    @Test
    fun `never places the menu above the safe top`() {
        val placement = placeSettingsMenu(
            anchor = SettingsMenuAnchor(left = 20f, top = 140f, width = 300f, height = 20f),
            viewportWidth = 400f,
            safeTop = 90f,
            safeBottom = 180f,
            desiredHeight = 200f,
            gap = 6f,
            maxHeightFraction = 0.6f,
        )

        assertTrue(placement.opensUp)
        assertEquals(90f, placement.top, 0.001f)
        assertEquals(44f, placement.height, 0.001f)
    }
}
