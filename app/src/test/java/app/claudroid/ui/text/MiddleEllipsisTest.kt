package app.claudroid.ui.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MiddleEllipsisTest {

    @Test
    fun shortTextIsReturnedUnchanged() {
        assertEquals("Opus", middleEllipsis("Opus", maxChars = 12))
        assertEquals("CLI 默认", middleEllipsis("CLI 默认", maxChars = 12))
    }

    @Test
    fun exactBudgetIsReturnedUnchanged() {
        assertEquals("claude-opus", middleEllipsis("claude-opus", maxChars = 11))
    }

    @Test
    fun keepsBothTheHeadAndTheTail() {
        val result = middleEllipsis("claude-opus-4-5-20251101", maxChars = 16)
        assertEquals("claude-o…0251101", result)
        assertTrue(result.length <= 16)
    }

    @Test
    fun veryNarrowBudgetBecomesTheEllipsis() {
        assertEquals("…", middleEllipsis("claude-opus", maxChars = 1))
    }

    @Test
    fun zeroOrNegativeBudgetIsEmpty() {
        assertEquals("", middleEllipsis("claude-opus", maxChars = 0))
        assertEquals("", middleEllipsis("claude-opus", maxChars = -3))
    }

    @Test
    fun neverExceedsTheCharacterBudget() {
        val text = "Opus · claude-opus-4-5-20251101"
        (1..text.length).forEach { budget ->
            assertTrue(
                "budget $budget produced ${middleEllipsis(text, budget)}",
                middleEllipsis(text, budget).length <= budget,
            )
        }
    }

    @Test
    fun customEllipsisIsUsed() {
        assertEquals("abc…hij", middleEllipsis("abcdefghij", maxChars = 7))
        assertEquals("ab...ij", middleEllipsis("abcdefghij", maxChars = 7, ellipsis = "..."))
    }
}
