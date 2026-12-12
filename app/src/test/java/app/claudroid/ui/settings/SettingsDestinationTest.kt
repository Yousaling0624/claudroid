package app.claudroid.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Saved routes are plain strings, so parsing has to survive case changes, stray
 * whitespace and names from a future build that this version does not know yet.
 */
class SettingsDestinationTest {

    @Test
    fun `every destination round-trips through its name`() {
        SettingsDestination.entries.forEach { destination ->
            assertEquals(destination, SettingsDestination.fromKey(destination.name))
        }
    }

    @Test
    fun `parsing ignores case and surrounding whitespace`() {
        assertEquals(SettingsDestination.API, SettingsDestination.fromKey(" api "))
        assertEquals(SettingsDestination.TIERS, SettingsDestination.fromKey("tiers"))
        assertEquals(SettingsDestination.ENGINE, SettingsDestination.fromKey("Engine"))
    }

    @Test
    fun `missing or unknown keys fall back to the root`() {
        assertEquals(SettingsDestination.ROOT, SettingsDestination.fromKey(null))
        assertEquals(SettingsDestination.ROOT, SettingsDestination.fromKey(""))
        assertEquals(SettingsDestination.ROOT, SettingsDestination.fromKey("   "))
        assertEquals(SettingsDestination.ROOT, SettingsDestination.fromKey("HOSTS_PICKER"))
    }

    @Test
    fun `future pages already parse their keys`() {
        assertEquals(SettingsDestination.HOSTS, SettingsDestination.fromKey("HOSTS"))
        assertEquals(SettingsDestination.HOST, SettingsDestination.fromKey("HOST"))
        assertEquals(SettingsDestination.FILES, SettingsDestination.fromKey("files"))
        assertEquals(SettingsDestination.BACKUP, SettingsDestination.fromKey(" Backup "))
    }
}
