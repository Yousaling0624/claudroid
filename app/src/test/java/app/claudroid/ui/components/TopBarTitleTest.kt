package app.claudroid.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TopBarTitleTest {

    @Test
    fun shortTitleIsUnchanged() {
        assertEquals("新对话", topBarTitle("新对话"))
    }

    @Test
    fun exactlyTenCharactersKeepsTheLastChar() {
        assertEquals("1234567890", topBarTitle("1234567890"))
    }

    @Test
    fun longTitleStopsAtTenCharactersWithAnEllipsis() {
        assertEquals("修复 PRoot 下…", topBarTitle("修复 PRoot 下硬链接失效的问题"))
    }

    @Test
    fun newlinesAndOuterSpacesCollapseToASingleLine() {
        assertEquals("a b", topBarTitle("  a\nb  "))
    }
}
