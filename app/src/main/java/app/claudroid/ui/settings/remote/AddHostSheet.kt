package app.claudroid.ui.settings.remote

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import app.claudroid.AppContainer
import app.claudroid.remote.PairingPayload
import app.claudroid.remote.RemoteException
import app.claudroid.ui.components.PrimaryButton
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.settings.components.SettingsCard
import app.claudroid.ui.settings.components.SettingsInput
import app.claudroid.ui.settings.components.SettingsItem
import app.claudroid.ui.settings.components.SettingsNote
import app.claudroid.ui.settings.components.SettingsNoteTone
import app.claudroid.ui.settings.components.SettingsSection
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Pairing flow: scan the daemon's QR or type the same three values by hand.
 *
 * The scan path hands the raw text straight to [PairingPayload.tryParse] before any
 * state changes. An invalid code only produces the neutral "不是有效的配对二维码"
 * note; the raw text is never kept, logged or placed on the clipboard.
 */
@Composable
internal fun AddHostSheet(
    container: AppContainer,
    onDismiss: () -> Unit,
    onPaired: (hostId: String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var baseUrl by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun pair(payload: PairingPayload) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                val profile = container.remote.pair(payload.baseUrl, payload.code, payload.name)
                // The one-time code has served its purpose; do not keep it on screen
                // or in saved instance state after a successful pair.
                code = ""
                busy = false
                onPaired(profile.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RemoteException) {
                error = e.message?.takeIf { it.isNotBlank() }
                    ?: "配对失败，请检查主机地址、配对码与网络后重试。"
                busy = false
            } catch (e: Throwable) {
                error = "配对失败，请检查主机地址、配对码与网络后重试。"
                busy = false
            }
        }
    }

    fun submitManual() {
        val payload = PairingPayload.tryParse(buildPairingText(baseUrl, code, name))
        if (payload == null) {
            error = when {
                baseUrl.isBlank() -> "先填写主机地址，例如 https://claude.example.com"
                code.trim().length != 8 -> "配对码是 8 位字符，请检查后重试"
                else -> "请检查主机地址与配对码；地址要以 http:// 或 https:// 开头"
            }
            return
        }
        pair(payload)
    }

    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        scanning = false
        val raw = result.contents
        if (raw == null) {
            // User pressed back in the scanner; no error and no pairing attempt.
            return@rememberLauncherForActivityResult
        }
        if (raw.length > 4096) {
            error = "不是有效的配对二维码"
            return@rememberLauncherForActivityResult
        }
        val payload = PairingPayload.tryParse(raw)
        if (payload == null) {
            error = "不是有效的配对二维码"
            return@rememberLauncherForActivityResult
        }
        baseUrl = payload.baseUrl
        code = payload.code
        name = payload.name
        pair(payload)
    }

    fun launchScan() {
        if (busy || scanning) return
        scanning = true
        error = null
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("对准主机终端上的配对二维码")
            setBeepEnabled(false)
            setOrientationLocked(false)
        }
        runCatching { scanLauncher.launch(options) }.onFailure {
            scanning = false
            error = "无法打开相机，请检查相机权限后重试。"
        }
    }

    AddHostSheetContent(
        baseUrl = baseUrl,
        code = code,
        name = name,
        busy = busy,
        scanning = scanning,
        error = error,
        onBaseUrlChange = { baseUrl = it.take(2048) },
        onCodeChange = { code = it.uppercase(Locale.ROOT).take(8) },
        onNameChange = { name = it.take(40) },
        onScan = ::launchScan,
        onSubmit = ::submitManual,
        onDismiss = onDismiss,
    )
}

/** Stateless body so previews and screenshots do not need an AppContainer. */
@Composable
internal fun AddHostSheetContent(
    baseUrl: String,
    code: String,
    name: String,
    busy: Boolean,
    scanning: Boolean,
    error: String?,
    onBaseUrlChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onScan: () -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = ClaudroidTheme.spacing
    RemoteSheet(
        title = "添加远程主机",
        subtitle = "主机运行 claudroid-bridge；地址与配对码都来自主机终端。",
        onDismiss = onDismiss,
    ) {
        SettingsSection(
            title = "扫码配对",
            description = "扫描主机终端上打印的二维码，地址和一次性配对码会自动填入并直接配对。",
        ) {
            SettingsCard {
                SettingsItem(
                    title = if (scanning) "正在打开相机…" else "扫描二维码",
                    subtitle = "需要相机权限",
                    icon = AppIcons.Plus,
                    enabled = !busy && !scanning,
                    value = if (scanning) "进行中" else null,
                    onClick = onScan,
                )
            }
        }

        SettingsSection(
            title = "手动填写",
            description = "也可以在主机上启动 claudroid-bridge start，按提示获取 8 位配对码；" +
                "经 Cloudflare Tunnel 暴露时，地址填隧道公网 URL。",
        ) {
            SettingsCard {
                SettingsInput(
                    label = "主机地址",
                    value = baseUrl,
                    onValueChange = onBaseUrlChange,
                    placeholder = "https://claude.example.com 或 http://192.168.1.5:8787",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    enabled = !busy,
                )
                SettingsInput(
                    label = "配对码",
                    value = code,
                    onValueChange = onCodeChange,
                    placeholder = "主机上显示的 8 位字符",
                    helper = if (code.isEmpty()) null else "已填写（${code.length}/8）",
                    enabled = !busy,
                )
                SettingsInput(
                    label = "显示名称（可选）",
                    value = name,
                    onValueChange = onNameChange,
                    placeholder = "例如「开发机」",
                    helper = "留空时使用主机名",
                    enabled = !busy,
                )
            }
            Spacer(Modifier.height(spacing.sm))
            PrimaryButton(
                text = if (busy) "正在配对…" else "开始配对",
                onClick = onSubmit,
                enabled = !busy && !scanning,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (error != null) {
            SettingsNote(error, tone = SettingsNoteTone.Danger)
        }
        SettingsNote(
            "配对码 10 分钟有效且只能使用一次。成功后手机会保存一个设备令牌，" +
                "可在主机上随时吊销。",
        )
    }
}

@Preview(name = "添加远程主机 · 浅色", widthDp = 360, heightDp = 520, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "添加远程主机 · 深色", widthDp = 360, heightDp = 520, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AddHostSheetPreview() {
    GlassPreviewHost {
        AddHostSheetContent(
            baseUrl = "https://claude.example.com",
            code = "ABCD2345",
            name = "开发机",
            busy = false,
            scanning = false,
            error = null,
            onBaseUrlChange = {},
            onCodeChange = {},
            onNameChange = {},
            onScan = {},
            onSubmit = {},
            onDismiss = {},
        )
    }
}
