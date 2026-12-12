package app.claudroid.ui.glass

import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/**
 * Regression guard for the glass modifier chain.
 *
 * [glassSurface] builds its material on the `Modifier` companion; returning that
 * material alone used to discard every modifier before it (`.fillMaxSize()`,
 * `.size()`, `pressFeedback`). On device that collapsed the floating pills to their
 * text and the round buttons to their glyphs. Both the backdrop path and the
 * no-backdrop fallback must fill the node the caller measured.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class GlassSurfaceSizingTest {

    @Test
    fun backdropGlassKeepsTheSizingBeforeIt() = assertGlassFills(glassEnabled = true)

    @Test
    fun fallbackGlassKeepsTheSizingBeforeIt() = assertGlassFills(glassEnabled = false)

    /** Dark tokens disable the fallback's cast shadow; that branch used to drop the chain too. */
    @Test
    fun darkFallbackGlassKeepsTheSizingBeforeIt() =
        assertGlassFills(glassEnabled = false, themeMode = 2)

    private fun assertGlassFills(glassEnabled: Boolean, themeMode: Int = 0) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        var measured: IntSize? = null
        activity.setContent {
            GlassPreviewHost(
                enabled = glassEnabled,
                themeMode = themeMode,
                width = null,
                height = null,
            ) {
                Box(Modifier.size(44.dp)) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .glassSurface(GlassSurfaceStyle.Chrome, CircleShape)
                            .onSizeChanged { measured = it },
                    ) {
                        // Smaller than the wrapper on purpose: before the fix the glass
                        // wrapped this content instead of filling the 44dp target.
                        Spacer(Modifier.size(20.dp))
                    }
                }
            }
        }
        shadowOf(Looper.getMainLooper()).idle()

        // Robolectric does not run the window traversal automatically; measure the
        // decor view so Compose lays the subject out.
        val decor = activity.window.decorView
        val width = activity.resources.displayMetrics.widthPixels
        val height = activity.resources.displayMetrics.heightPixels
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, width, height)
        shadowOf(Looper.getMainLooper()).idle()

        val expected = (44 * activity.resources.displayMetrics.density).roundToInt()
        assertEquals("glass must keep fillMaxSize width", expected, measured?.width)
        assertEquals("glass must keep fillMaxSize height", expected, measured?.height)
    }
}
