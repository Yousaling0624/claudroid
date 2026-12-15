package app.claudroid.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.claudroid.ui.glass.GlassSurfaceStyle
import app.claudroid.ui.glass.GlassTokens
import app.claudroid.ui.glass.blurForLevel
import app.claudroid.ui.glass.blurScaleForLevel
import app.claudroid.ui.glass.glassTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the hand-off boundaries that are easy to drift while the old `AppColors`
 * and the new `ClaudroidColors` coexist: the brand accent, the warm dark canvas,
 * and the dark-glass fixes (no shadow glow, a 8–12% border, a gentler lens).
 */
class ClaudroidTokensTest {

    @Test
    fun accentStaysTerracottaInBothThemes() {
        assertEquals(Color(0xFFD97757), LightClaudroidColors.accent)
        assertEquals(Color(0xFFD97757), DarkClaudroidColors.accent)
    }

    @Test
    fun surfacesStillMapPaperAndSurface1() {
        assertEquals(Color(0xFFFBF9F4), LightClaudroidColors.surface)
        assertEquals(Color(0xFFF0EAE0), LightClaudroidColors.surfaceRaised)
        assertEquals(Color(0xFF2C2C2A), DarkClaudroidColors.surface)
        assertEquals(Color(0xFF2C2C2A), DarkClaudroidColors.surfaceRaised)
    }

    @Test
    fun darkCanvasIsWarmNearBlackNotPureBlack() {
        val background = DarkClaudroidColors.background
        assertEquals(Color(0xFF1C1B1A), background)
        assertTrue("red must dominate blue in a warm charcoal", background.red > background.blue)
        assertTrue("must not collapse to pure black", background.red > 0.02f)
    }

    @Test
    fun alertIsItsOwnHighSignalRole() {
        assertEquals(Color(0xFFE5534B), LightClaudroidColors.alert)
        // The banner must not reuse the muted destructive text role.
        assertNotEquals(LightClaudroidColors.alert, LightClaudroidColors.danger)
        // Dark mode lifts the red so 12sp text stays readable on the tinted fill.
        assertTrue(DarkClaudroidColors.alert.red > LightClaudroidColors.alert.red)
    }

    @Test
    fun compactDensityTightensRowsAndType() {
        val standard = ClaudroidDensity()
        val compact = ClaudroidDensity(compact = true)
        assertEquals(32.dp, standard.chatMessageGap)
        assertEquals(20.dp, compact.chatMessageGap)
        assertEquals(52.dp, standard.drawerRowHeight)
        assertEquals(46.dp, compact.drawerRowHeight)
        assertTrue(compact.listFontScale < standard.listFontScale)
    }

    @Test
    fun listScaleKeepsTheFamilyAndOnlyShrinksSpecifiedMetrics() {
        val style = TextStyle(fontSize = 16.sp, lineHeight = 24.sp)
        val scaled = style.listScale(0.5f)
        assertEquals(8.sp, scaled.fontSize)
        assertEquals(12.sp, scaled.lineHeight)
        assertEquals(16.sp, style.listScale(1f).fontSize)
    }

    @Test
    fun shapeScaleHasOnlyFourSteps() {
        val shapes = ClaudroidShapes()
        assertEquals(12.dp, shapes.small)
        assertEquals(20.dp, shapes.medium)
        assertEquals(28.dp, shapes.large)
        assertEquals(CircleShape, shapes.fullShape)
        assertNotEquals(shapes.smallShape, shapes.mediumShape)
        assertNotEquals(shapes.mediumShape, shapes.largeShape)
    }

    @Test
    fun spacingScaleIsTheQuietSixStepRhythm() {
        val spacing = ClaudroidSpacing()
        assertEquals(
            listOf(4.dp, 8.dp, 12.dp, 16.dp, 24.dp, 32.dp),
            listOf(spacing.xxs, spacing.xs, spacing.sm, spacing.md, spacing.lg, spacing.xl),
        )
    }

    @Test
    fun chromeTargetsMeetTheTouchFloor() {
        val sizes = ClaudroidSizes()
        assertEquals(44.dp, sizes.chromeButton)
        assertEquals(40.dp, sizes.composerAction)
        assertTrue("the bar must fit the round buttons", sizes.topBarHeight >= sizes.chromeButton)
        assertTrue("the model pill must leave room for the title", sizes.modelPillMaxWidth > sizes.chromeButton)
    }

    @Test
    fun backgroundGradientIsPresentButSubtle() {
        listOf(LightClaudroidColors, DarkClaudroidColors).forEach { colors ->
            assertNotEquals(colors.backgroundGradientTop, colors.backgroundGradientBottom)
            assertTrue(
                "light comes from above: the top end must be the lighter one",
                colors.backgroundGradientTop.red > colors.backgroundGradientBottom.red,
            )
            val delta = kotlin.math.abs(
                colors.backgroundGradientTop.red - colors.backgroundGradientBottom.red
            )
            assertTrue("gradient must stay a wash, not a band (delta=$delta)", delta < 0.05f)
        }
    }

    @Test
    fun darkGlassUsesRimInsteadOfCastGlow() {
        GlassSurfaceStyle.values().forEach { style ->
            val light = glassTokens(style, dark = false)
            val dark = glassTokens(style, dark = true)

            assertEquals("dark glass must not cast a glow shadow", 0f, dark.shadowAlpha, 0f)
            assertEquals(0.dp, dark.fallbackShadowElevation)
            assertTrue("dark lens height must not exceed light", dark.lensHeight <= light.lensHeight)
            assertTrue("dark lens amount must not exceed light", dark.lensAmount <= light.lensAmount)
            // Dark depth comes from the top-left rim and the top/bottom edges, not a
            // perimeter halo. The rim may glow, but only in the 1dp border band and
            // never as a 0.3+ white stroke on a 40dp button.
            assertTrue("dark rim must stay visible", dark.rimStartAlpha in 0.14f..0.28f)
            assertTrue("dark rim must fade out", dark.rimEndAlpha in 0.01f..0.05f)
            assertTrue("dark rim must dominate its fade", dark.rimStartAlpha > dark.rimEndAlpha * 3f)
            assertTrue("dark pane keeps a quiet top light line", dark.topLineAlpha in 0.04f..0.18f)
            assertTrue("light pane top line stays a hairline wash", light.topLineAlpha in 0.04f..0.18f)
            assertTrue("top line is a single hairline, not a 2dp white bar", GlassTokens.TopLineHeight == 1.dp)
            assertTrue("dark highlight stays a subtle sheen", dark.highlightAlpha <= 0.12f)
            assertTrue("dark pane keeps a bottom inner edge", dark.bottomEdgeAlpha > 0f)
            assertTrue("blur radius stays in the 20–28dp band", dark.blurRadius in 20.dp..28.dp)
            assertTrue("light blur radius stays in the 20–28dp band", light.blurRadius in 20.dp..28.dp)
            assertEquals(1.30f, dark.saturation, 0.0001f)
        }
    }

    @Test
    fun glassColorControlsUseNeutralBrightness() {
        // colorControls' brightness is additive 0–1: 0 leaves the backdrop alone, 1
        // adds full white and clips every glass pane to a solid white sticker.
        assertEquals(0f, GlassTokens.NeutralBrightness, 0f)
        assertNotEquals(1f, GlassTokens.NeutralBrightness, 0f)
        assertEquals(1f, GlassTokens.NeutralContrast, 0f)
    }

    @Test
    fun blurPresetsAreVisiblyDifferent() {
        // Low/mid/high must not be 0.7x/1.0x/1.35x (indistinguishable once blurred);
        // low is under half, high is double the medium radius.
        val base = 24.dp
        assertEquals(0.dp, base.blurForLevel(0))
        assertEquals(24.dp, base.blurForLevel(2))
        assertTrue(base.blurForLevel(1) < base * 0.5f)
        assertTrue(base.blurForLevel(3) >= base * 1.9f)
        assertEquals(0f, blurScaleForLevel(0), 0f)
        assertTrue(blurScaleForLevel(1) < 0.7f)
        assertEquals(1f, blurScaleForLevel(2), 0f)
        assertTrue(blurScaleForLevel(3) >= 1.9f)
    }

    @Test
    fun lightGlassTintStaysTranslucent() {
        // A 0.5–0.6 paper tint read as an opaque cream card, not glass.
        GlassSurfaceStyle.values().forEach { style ->
            val light = glassTokens(style, dark = false)
            assertTrue("light ${style.name} tint <= 0.45", light.tintAlpha <= 0.45f)
            assertTrue("light ${style.name} sheen <= 0.10", light.sheenAlpha <= 0.10f)
        }
    }

    @Test
    fun fixedRecipeBlurClampsOutOfRangeLevels() {
        assertEquals(blurScaleForLevel(-4), blurScaleForLevel(0))
        assertEquals(blurScaleForLevel(99), blurScaleForLevel(3))
    }
}
