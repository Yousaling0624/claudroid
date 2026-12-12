package app.claudroid.ui.gallery

import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import app.claudroid.data.AppSettings
import app.claudroid.engine.EngineManager
import app.claudroid.remote.RemoteHostProfile
import app.claudroid.remote.RemotePhase
import app.claudroid.remote.RemoteRuntime
import app.claudroid.remote.RemoteTunnelStatus
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.settings.RootPage
import app.claudroid.ui.settings.remote.HostsPageContent
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * JVM screenshot coverage for the three pages that most often regress: the settings
 * root, the remote-host list and the debug design gallery.
 *
 * Robolectric renders the real Compose tree with Android resources; Roborazzi writes
 * a PNG per case. The test asserts the file exists and is a valid PNG rather than
 * comparing golden pixels, so it is deterministic across machines while still giving
 * reviewers a light/dark artifact to inspect. Blur is intentionally disabled here:
 * RenderEffect is not part of Robolectric's graphics contract, and the layout/colour
 * skeleton is what this test protects.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h720dp-xhdpi")
class DesignGalleryScreenshotTest {

    @Before
    fun enableRecording() {
        System.setProperty("roborazzi.test.record", "true")
    }

    @Test
    fun settingsRootLight() = capture("settings-root-light", dark = false) {
        SettingsRoot()
    }

    @Test
    fun settingsRootDark() = capture("settings-root-dark", dark = true) {
        SettingsRoot()
    }

    @Test
    fun remoteHostsLight() = capture("remote-hosts-light", dark = false) {
        RemoteHosts()
    }

    @Test
    fun remoteHostsDark() = capture("remote-hosts-dark", dark = true) {
        RemoteHosts()
    }

    @Test
    fun designGalleryLight() = capture("design-gallery-light", dark = false) {
        DesignGalleryScreen(onBack = {})
    }

    @Test
    fun designGalleryDark() = capture("design-gallery-dark", dark = true) {
        DesignGalleryScreen(onBack = {})
    }

    @Composable
    private fun SettingsRoot() {
        RootPage(
            settings = AppSettings(model = "auto/dfmodel[1m]"),
            engineState = EngineManager.State(prootAvailable = true),
            scrollState = rememberScrollState(),
            backLabel = "返回",
            onBack = {},
            onOpen = {},
        )
    }

    @Composable
    private fun RemoteHosts() {
        HostsPageContent(
            hosts = listOf(
                host("h1", "开发机", "https://claude.example.com", "devbox"),
                host("h2", "办公室主机", "http://192.168.1.5:8787", "office"),
            ),
            defaultHostId = "h1",
            runtime = mapOf(
                "h1" to RemoteRuntime(RemotePhase.ONLINE),
                "h2" to RemoteRuntime(RemotePhase.ERROR, "与主机的连接已断开，正在重连…"),
            ),
            busyHostId = null,
            busyLabel = null,
            notice = null,
            onBack = {},
            onOpenHost = {},
            onActions = {},
            onAdd = {},
        )
    }

    private fun host(
        id: String,
        name: String,
        baseUrl: String,
        hostName: String,
    ): RemoteHostProfile = RemoteHostProfile(
        id = id,
        name = name,
        baseUrl = baseUrl,
        tokenSealed = "",
        hostName = hostName,
        platform = "linux x64",
        protocol = 1,
        lastSeenAt = 1_800_000_000_000L,
        defaultCwd = "/home/dev/project",
        workspaceRoots = listOf("/home/dev"),
        tunnel = RemoteTunnelStatus(
            mode = "quick",
            state = "up",
            url = "https://demo.trycloudflare.com",
        ),
        permissionMode = "auto",
    )

    private fun capture(name: String, dark: Boolean, content: @Composable () -> Unit) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            GlassPreviewHost(
                enabled = false,
                themeMode = if (dark) 2 else 1,
                width = null,
                height = null,
            ) {
                content()
            }
        }
        shadowOf(Looper.getMainLooper()).idle()

        // Robolectric does not run the window traversal automatically; measure the
        // decor view at the qualifier size so Compose lays out at 360×720dp.
        val decor = activity.window.decorView
        val width = activity.resources.displayMetrics.widthPixels
        val height = activity.resources.displayMetrics.heightPixels
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, width, height)
        shadowOf(Looper.getMainLooper()).idle()

        val out = File("build/screenshots/$name.png")
        out.parentFile?.mkdirs()
        decor.captureRoboImage(out.absolutePath)

        assertTrue("screenshot missing: ${out.absolutePath}", out.isFile && out.length() > 0)
        val magic = out.inputStream().use { it.readNBytes(8) }
        assertTrue(
            "not a PNG: ${out.absolutePath}",
            magic.contentEquals(
                byteArrayOf(
                    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                )
            ),
        )
    }
}
