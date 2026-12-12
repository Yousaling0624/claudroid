package app.claudroid.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlashPaletteTest {

    private fun actions(
        isRemote: Boolean = false,
        running: Boolean = false,
        lastAssistantId: String? = null,
    ): List<SlashAction> = chatSlashCommands(isRemote, running, lastAssistantId).map { it.action }

    @Test
    fun localPaletteKeepsModelAndWorkspace() {
        val result = actions()
        assertTrue(result.contains(SlashAction.MODEL))
        assertTrue(result.contains(SlashAction.WORKSPACE))
    }

    @Test
    fun remotePaletteHidesModelAndWorkspace() {
        val result = actions(isRemote = true)
        assertFalse(result.contains(SlashAction.MODEL))
        assertFalse(result.contains(SlashAction.WORKSPACE))
        // Everything else that is not local-only stays available on a remote chat.
        assertTrue(result.contains(SlashAction.NEW_CHAT))
        assertTrue(result.contains(SlashAction.ATTACH))
        assertTrue(result.contains(SlashAction.SETTINGS))
    }

    @Test
    fun localChatOffersPlanPermissionsAndHelp() {
        val result = actions()
        assertTrue(result.contains(SlashAction.PLAN))
        assertTrue(result.contains(SlashAction.PERMISSIONS))
        assertTrue(result.contains(SlashAction.HELP))
    }

    @Test
    fun remoteChatHidesPermissionModeCommandsButKeepsHelp() {
        val result = actions(isRemote = true)
        assertFalse(result.contains(SlashAction.PLAN))
        assertFalse(result.contains(SlashAction.PERMISSIONS))
        assertTrue(result.contains(SlashAction.HELP))
    }

    @Test
    fun runningShowsStopInsteadOfRetry() {
        val result = actions(running = true, lastAssistantId = "m1")
        assertTrue(result.contains(SlashAction.STOP))
        assertFalse(result.contains(SlashAction.RETRY))
    }

    @Test
    fun idleWithAssistantShowsRetry() {
        val result = actions(running = false, lastAssistantId = "m1")
        assertTrue(result.contains(SlashAction.RETRY))
        assertFalse(result.contains(SlashAction.STOP))
    }

    @Test
    fun idleWithoutAssistantHasNeitherStopNorRetry() {
        val result = actions(running = false, lastAssistantId = null)
        assertFalse(result.contains(SlashAction.RETRY))
        assertFalse(result.contains(SlashAction.STOP))
    }
}
