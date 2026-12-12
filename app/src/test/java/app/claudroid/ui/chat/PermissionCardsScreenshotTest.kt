package app.claudroid.ui.chat

import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.claudroid.chat.AskAnswer
import app.claudroid.chat.AskUserQuestionInput
import app.claudroid.chat.PendingPermission
import app.claudroid.ui.theme.ClaudroidTheme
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
 * JVM screenshot coverage for the two inline permission cards. The assertions only
 * require a valid PNG; the files are the artifact reviewers look at before a device
 * smoke test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h760dp-xxhdpi")
class PermissionCardsScreenshotTest {

    @Before
    fun enableRecording() {
        System.setProperty("roborazzi.test.record", "true")
    }

    @Test
    fun permissionCardLight() = capture("permission-card-light", dark = false) {
        PermissionCard(permission = permission(expired = false), onRespond = { _, _ -> })
        PermissionCard(permission = permission(expired = true), onRespond = { _, _ -> })
    }

    @Test
    fun permissionCardDark() = capture("permission-card-dark", dark = true) {
        PermissionCard(permission = permission(expired = false), onRespond = { _, _ -> })
        PermissionCard(permission = permission(expired = true), onRespond = { _, _ -> })
    }

    @Test
    fun questionCardLight() = capture("question-card-light", dark = false) {
        QuestionCard(
            permission = permission(expired = false),
            input = AskUserQuestionInput.tryParse(askJson),
            onSubmit = {},
            onSkip = {},
            initialAnswers = answers(),
        )
        QuestionCard(
            permission = permission(expired = true),
            input = null,
            onSubmit = {},
            onSkip = {},
        )
    }

    @Test
    fun questionCardDark() = capture("question-card-dark", dark = true) {
        QuestionCard(
            permission = permission(expired = false),
            input = AskUserQuestionInput.tryParse(askJson),
            onSubmit = {},
            onSkip = {},
            initialAnswers = answers(),
        )
        QuestionCard(
            permission = permission(expired = true),
            input = null,
            onSubmit = {},
            onSkip = {},
        )
    }

    private fun permission(expired: Boolean) = PendingPermission(
        requestId = if (expired) "shot-expired" else "shot-live",
        toolName = "Bash",
        inputJson = """{"command":"rm -rf build && ./gradlew assembleDebug","description":"清理并构建调试包"}""",
        title = "Claude 想执行构建命令",
        description = "会在主机的工作区里运行构建脚本，并写入 build 目录。",
        expiresAt = if (expired) {
            System.currentTimeMillis() - 5_000
        } else {
            System.currentTimeMillis() + 118_000
        },
    )

    private fun answers() = listOf(
        AskAnswer(selected = setOf("预发布")),
        AskAnswer(
            selected = setOf("真机冒烟", "单元测试"),
            otherSelected = true,
            otherText = "再跑一次 lint",
        ),
    )

    private fun capture(
        name: String,
        dark: Boolean,
        content: @Composable () -> Unit,
    ) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            ClaudroidTheme(themeMode = if (dark) 2 else 1) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(ClaudroidTheme.colors.background)
                        .padding(16.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        content()
                    }
                }
            }
        }
        shadowOf(Looper.getMainLooper()).idle()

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
                ),
            ),
        )
    }

    private companion object {
        val askJson = """
            {
              "questions": [
                {
                  "question": "选择要部署的环境？",
                  "header": "部署",
                  "multiSelect": false,
                  "options": [
                    {"label": "预发布", "description": "先验证再上线"},
                    {"label": "生产", "description": "直接对外"}
                  ]
                },
                {
                  "question": "需要同时执行哪些检查？",
                  "header": "检查",
                  "multiSelect": true,
                  "options": [
                    {"label": "单元测试"},
                    {"label": "静态分析"},
                    {"label": "真机冒烟"}
                  ]
                }
              ]
            }
        """.trimIndent()
    }
}
