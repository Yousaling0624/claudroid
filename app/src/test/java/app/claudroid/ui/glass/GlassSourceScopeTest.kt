package app.claudroid.ui.glass

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import app.claudroid.ui.components.GlassSourceBox
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Regression guard for the glass-inside-its-own-source crash.
 *
 * A settings page records its scrolling content into the shared page layer, and glass
 * controls inside that content (LiquidToggle, GhostButton/PrimaryButton) used to sample
 * that same layer. That is a RenderNode cycle: RenderThread overflowed its stack in
 * `RenderNode::prepareTreeImpl` as soon as a page with glass children opened.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class GlassSourceScopeTest {

    @Test
    fun glassInsideItsOwnSourceCannotSampleIt() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        var root: LayerBackdrop? = null
        var outsideResolved: Backdrop? = null
        var insideResolved: Backdrop? = null
        var insideRoot: LayerBackdrop? = null
        activity.setContent {
            val backdrop = rememberLayerBackdrop()
            root = backdrop
            CompositionLocalProvider(LocalRootGlassBackdrop provides backdrop) {
                outsideResolved = sampleableBackdrop(backdrop)
                GlassSourceBox(backdrop) {
                    insideRoot = LocalRootGlassBackdrop.current
                    insideResolved = sampleableBackdrop(backdrop)
                }
            }
        }
        shadowOf(Looper.getMainLooper()).idle()

        assertSame("outside the source the page layer stays sampleable", root, outsideResolved)
        assertSame("the root layer stays visible to chrome inside the page", root, insideRoot)
        assertNull("a glass child must not sample the layer recording it", insideResolved)
    }
}
