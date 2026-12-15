package app.claudroid.ui.settings

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import app.claudroid.AppContainer
import app.claudroid.BuildConfig
import app.claudroid.core.Logx
import app.claudroid.core.Paths
import app.claudroid.data.ApiFlavor
import app.claudroid.data.AppRelease
import app.claudroid.data.AppSettings
import app.claudroid.data.AuthStyle
import app.claudroid.data.EffortLevel
import app.claudroid.data.EngineMode
import app.claudroid.data.ModelTier
import app.claudroid.data.PermissionMode
import app.claudroid.data.ProviderPreset
import app.claudroid.data.Providers
import app.claudroid.data.ReleaseCheck
import app.claudroid.data.ReleaseStatus
import app.claudroid.data.UiDensity
import app.claudroid.data.activeProviderPreset
import app.claudroid.data.activeTierSummary
import app.claudroid.data.tierMappingLabel
import app.claudroid.engine.EngineManager
import app.claudroid.engine.openai.ModelCatalog
import app.claudroid.ui.components.CodeCard
import app.claudroid.ui.components.GhostButton
import app.claudroid.ui.components.GlassIconButton
import app.claudroid.ui.components.ModelListSheet
import app.claudroid.ui.components.PrimaryButton
import app.claudroid.ui.components.SettingsGlassDialog
import app.claudroid.ui.components.pageTransition
import app.claudroid.ui.components.pressFeedback
import app.claudroid.ui.components.quietClickable
import app.claudroid.ui.gallery.DesignGalleryScreen
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.glass.LiquidToggle
import app.claudroid.ui.glass.rememberPageGlass
import app.claudroid.ui.settings.backup.BackupPage
import app.claudroid.ui.settings.components.SettingsCard
import app.claudroid.ui.settings.components.SettingsDropdown
import app.claudroid.ui.settings.components.SettingsInput
import app.claudroid.ui.settings.components.SettingsItem
import app.claudroid.ui.settings.components.SettingsNote
import app.claudroid.ui.settings.components.SettingsNoteTone
import app.claudroid.ui.settings.components.SettingsOption
import app.claudroid.ui.settings.components.SettingsScaffold
import app.claudroid.ui.settings.components.SettingsSection
import app.claudroid.ui.settings.components.filterLogLines
import app.claudroid.ui.settings.components.networkProxyLabel
import app.claudroid.ui.settings.components.validateClaudeWorkDir
import app.claudroid.ui.settings.components.validateNetworkProxy
import app.claudroid.ui.settings.remote.RemoteFilesPage
import app.claudroid.ui.settings.remote.RemoteHostDetailPage
import app.claudroid.ui.settings.remote.RemoteHostsPage
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.LocalReduceMotion
import app.claudroid.ui.theme.SettingsType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ModelTarget { DEFAULT, SMALL }

/** The three pages that earn a real third level instead of an inline control. */
private enum class SubPage(val parent: SettingsDestination) {
    PERMISSIONS(SettingsDestination.ENGINE),
    ENGINE_LOGS(SettingsDestination.ABOUT),
    EXTRA_ENV(SettingsDestination.ADVANCED),
}

/**
 * Destinations with a page body. Everything else parses its key but falls back to the
 * root until its page lands, so a saved route can never show an empty screen.
 */
private val ImplementedDestinations = setOf(
    SettingsDestination.ROOT,
    SettingsDestination.API,
    SettingsDestination.TIERS,
    SettingsDestination.ENGINE,
    SettingsDestination.LABS,
    SettingsDestination.APPEARANCE,
    SettingsDestination.WORKSPACE,
    SettingsDestination.ADVANCED,
    SettingsDestination.ABOUT,
    SettingsDestination.HOSTS,
    SettingsDestination.HOST,
    SettingsDestination.FILES,
    SettingsDestination.BACKUP,
)

private fun SettingsDestination.routed(): SettingsDestination =
    if (this in ImplementedDestinations) this else SettingsDestination.ROOT

/**
 * Host detail and files cannot render without the host they belong to. A restored
 * route with no saved host (or a deep link straight to HOST) shows the host list
 * instead of a page stuck on "reading host".
 */
private fun SettingsDestination.resolved(hostId: String?): SettingsDestination = when {
    (this == SettingsDestination.HOST || this == SettingsDestination.FILES) && hostId == null ->
        SettingsDestination.HOSTS
    else -> routed()
}

private val RootEntries = listOf(
    SettingsDestination.API,
    SettingsDestination.TIERS,
    SettingsDestination.ENGINE,
    SettingsDestination.LABS,
    SettingsDestination.APPEARANCE,
    SettingsDestination.WORKSPACE,
    SettingsDestination.HOSTS,
    SettingsDestination.ADVANCED,
    SettingsDestination.BACKUP,
    SettingsDestination.ABOUT,
)

private const val ProviderCustom = "custom"
private const val TierDefault = "DEFAULT"

private val ThemeLabels = listOf("跟随系统", "浅色", "深色")
private val BlurLabels = listOf("关", "低", "中", "高")

private fun destinationTitle(destination: SettingsDestination): String = when (destination) {
    SettingsDestination.ROOT -> "设置"
    SettingsDestination.API -> "接口与模型"
    SettingsDestination.TIERS -> "模型档位"
    SettingsDestination.ENGINE -> "引擎与权限"
    SettingsDestination.LABS -> "功能与实验"
    SettingsDestination.APPEARANCE -> "外观"
    SettingsDestination.WORKSPACE -> "工作区"
    SettingsDestination.ADVANCED -> "高级"
    SettingsDestination.ABOUT -> "关于"
    SettingsDestination.HOSTS -> "远程主机"
    SettingsDestination.HOST -> "主机"
    SettingsDestination.FILES -> "文件"
    SettingsDestination.BACKUP -> "备份与恢复"
}

private fun destinationIcon(destination: SettingsDestination): ImageVector = when (destination) {
    SettingsDestination.ROOT -> AppIcons.Settings
    SettingsDestination.API -> AppIcons.Plug
    SettingsDestination.TIERS -> AppIcons.Layers
    SettingsDestination.ENGINE -> AppIcons.Shield
    SettingsDestination.LABS -> AppIcons.Flask
    SettingsDestination.APPEARANCE -> AppIcons.Palette
    SettingsDestination.WORKSPACE -> AppIcons.Folder
    SettingsDestination.ADVANCED -> AppIcons.Sliders
    SettingsDestination.ABOUT -> AppIcons.Info
    SettingsDestination.HOSTS, SettingsDestination.HOST -> AppIcons.Globe
    SettingsDestination.FILES -> AppIcons.Folder
    SettingsDestination.BACKUP -> AppIcons.Share
}

private fun destinationSummary(
    destination: SettingsDestination,
    settings: AppSettings,
): String = when (destination) {
    SettingsDestination.API -> "协议、Base URL、Key、默认与小模型"
    SettingsDestination.TIERS -> activeTierSummary(settings)
    SettingsDestination.ENGINE -> "安装、运行方式、Root 与权限模式"
    SettingsDestination.LABS -> "Effort、子代理模型与实验开关"
    SettingsDestination.APPEARANCE -> "主题、模糊与系统动效"
    SettingsDestination.WORKSPACE -> "/work 预览、存储与清理"
    SettingsDestination.HOSTS -> "配对二维码、隧道与远程文件"
    SettingsDestination.ADVANCED -> "自动更新、系统提示词、环境变量、轮数"
    SettingsDestination.BACKUP -> "本地导出、WebDAV / S3 / GitHub 与自动备份"
    SettingsDestination.ABOUT -> "版本、发布、引擎日志与自检"
    else -> ""
}

/** One shared explanation for the auth row and its picker options. */
private fun authStyleHint(style: AuthStyle): String = when (style) {
    AuthStyle.BEARER -> "发送 Authorization: Bearer <key>（多数自建网关用这个）"
    AuthStyle.API_KEY -> "发送 x-api-key: <key>（Anthropic 官方风格）"
    AuthStyle.BOTH -> "两种头都发；若网关报重复鉴权请只选一种"
}

/**
 * Settings shell. State for async operations, sheets and dialogs stays here so a model
 * fetch or a connection test survives navigation between pages; the page bodies below
 * are stateless content composables so they can be previewed with sample data.
 *
 * @param initialDestination page to open on first composition (deep link or a caller
 *   that knows where the user wants to land). A restored route wins over it, and a
 *   destination without a page yet falls back to the root.
 */
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenWorkspace: () -> Unit,
    initialDestination: SettingsDestination? = null,
    onOpenSession: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current.applicationContext
    val workspacePath = remember(appContext) { Paths.workspace(appContext).absolutePath }
    val settings by container.settings.flow.collectAsState(initial = AppSettings())
    val engineState by container.engine.state.collectAsState()
    val logs by Logx.lines.collectAsState()
    val reduceMotion = LocalReduceMotion.current
    // The model/tier sheets and the uninstall dialog still use the legacy glass
    // material. They sample the same root layer the page scaffolds draw into.
    val frostedState = rememberPageGlass()
    // AnimatedContent disposes the outgoing page, so a page-local rememberScrollState
    // would forget where the user was. Keep one state per destination for the life of
    // the settings screen; returning from a third-level page lands back on its row.
    val scrollStates = remember { mutableMapOf<String, ScrollState>() }

    // A host detail or file page belongs to one host; the id is saved so rotation keeps
    // the same host, and the files page remembers where it was opened from so back
    // lands on the page the user came from instead of guessing.
    var remoteHostId by rememberSaveable { mutableStateOf<String?>(null) }
    var remoteFilesParent by rememberSaveable { mutableStateOf(SettingsDestination.HOSTS.name) }

    // Saved as destination names so rotation (or process restore) keeps the open detail
    // or sub-page; unknown names fall back to the root in SettingsDestination.fromKey.
    var pageName by rememberSaveable {
        mutableStateOf((initialDestination ?: SettingsDestination.ROOT).resolved(remoteHostId).name)
    }
    val page = SettingsDestination.fromKey(pageName).resolved(remoteHostId)
    var subPageName by rememberSaveable { mutableStateOf<String?>(null) }
    val subPage = subPageName?.let { runCatching { SubPage.valueOf(it) }.getOrNull() }
    val currentPage = subPage?.parent ?: page

    var testingEngine by remember { mutableStateOf(false) }
    var modelList by remember { mutableStateOf<List<String>>(emptyList()) }
    var modelTarget by remember { mutableStateOf<ModelTarget?>(null) }
    var tierSheet by remember { mutableStateOf<ModelTier?>(null) }
    var loadingModels by remember { mutableStateOf(false) }
    var modelError by remember { mutableStateOf<String?>(null) }
    var testingConnection by remember { mutableStateOf(false) }
    var connectionMessage by remember { mutableStateOf<String?>(null) }
    var connectionOk by remember { mutableStateOf(false) }
    var usage by remember { mutableStateOf<EngineManager.StorageUsage?>(null) }
    var turnBusy by remember { mutableStateOf(container.engine.busy) }
    var showUninstall by remember { mutableStateOf(false) }
    // Debug-only design gallery. It is an overlay rather than a route so a release
    // build has no saved destination that can point at it.
    var showGallery by rememberSaveable { mutableStateOf(false) }
    var release by remember { mutableStateOf<AppRelease?>(null) }
    var releaseError by remember { mutableStateOf<String?>(null) }
    var checkingRelease by remember { mutableStateOf(true) }

    suspend fun checkRelease() {
        checkingRelease = true
        ReleaseCheck.fetch()
            .onSuccess {
                release = it
                releaseError = null
            }
            .onFailure { releaseError = it.message ?: "网络不可用" }
        checkingRelease = false
    }

    fun fetchModels() {
        loadingModels = true
        modelError = null
        scope.launch {
            runCatching { ModelCatalog.fetch(settings) }
                .onSuccess { result ->
                    if (result.models.isEmpty()) {
                        modelError = "接口返回为空：${result.endpoint}。请检查 Base URL 与协议是否匹配。"
                    } else {
                        modelList = result.models
                        modelTarget = ModelTarget.DEFAULT
                    }
                }
                .onFailure {
                    modelError = "拉取失败：${it.message ?: "网络不可用"}。检查 Base URL、Key 与鉴权方式后重试。"
                }
            loadingModels = false
        }
    }

    fun testConnection() {
        testingConnection = true
        connectionMessage = "正在连接…"
        connectionOk = false
        scope.launch {
            runCatching { ModelCatalog.fetch(settings) }
                .onSuccess { result ->
                    if (result.models.isEmpty()) {
                        connectionOk = false
                        connectionMessage = "已连接，但模型列表为空：${result.endpoint}。请确认端点与协议是否匹配。"
                    } else {
                        connectionOk = true
                        connectionMessage = "连接成功 · ${result.models.size} 个可用模型"
                    }
                }
                .onFailure {
                    connectionOk = false
                    connectionMessage =
                        "连接失败：${it.message ?: "网络不可用"}。检查 Base URL、API Key 与鉴权方式后重试。"
                }
            testingConnection = false
        }
    }

    fun setActiveTier(tier: ModelTier?) {
        scope.launch { container.settings.edit { it.copy(activeTier = tier?.name ?: "") } }
    }

    fun selectAutoModel() {
        scope.launch { container.settings.edit { it.copy(activeTier = AppSettings.AUTO_MODEL) } }
    }

    fun openPage(target: SettingsDestination) {
        subPageName = null
        pageName = target.resolved(remoteHostId).name
    }

    fun openHost(hostId: String) {
        subPageName = null
        remoteHostId = hostId
        pageName = SettingsDestination.HOST.name
    }

    fun openRemoteFiles(hostId: String, parent: SettingsDestination) {
        subPageName = null
        remoteHostId = hostId
        remoteFilesParent = parent.name
        pageName = SettingsDestination.FILES.name
    }

    fun openSub(target: SubPage) {
        subPageName = target.name
    }

    fun goBack() {
        when {
            subPage != null -> subPageName = null
            // Files belong to a host; return to the page they were opened from.
            currentPage == SettingsDestination.FILES ->
                pageName = SettingsDestination.fromKey(remoteFilesParent).name
            currentPage == SettingsDestination.HOST ->
                pageName = SettingsDestination.HOSTS.name
            currentPage != SettingsDestination.ROOT -> pageName = SettingsDestination.ROOT.name
            else -> onBack()
        }
    }

    LaunchedEffect(Unit) { checkRelease() }
    LaunchedEffect(engineState.installedVersion) {
        usage = if (engineState.installedVersion == null) null else container.engine.storageUsage()
    }
    // A chat turn never moves `engineState.phase` to Working, and `busy` is a plain
    // field, so it has to be sampled while the engine page is visible. Polling at the
    // shell keeps the page stateless without leaving the uninstall button enabled
    // during a turn.
    LaunchedEffect(currentPage) {
        if (currentPage == SettingsDestination.ENGINE) {
            while (true) {
                turnBusy = container.engine.busy
                delay(500)
            }
        }
    }

    // One handler covers sub-page -> detail -> root; root back is left to MainActivity's
    // route handler. Sheets/dialogs register their own handler later and therefore win.
    BackHandler(enabled = subPage != null || currentPage != SettingsDestination.ROOT) {
        goBack()
    }

    val destination = subPage?.let { "sub:${it.name}" } ?: currentPage.name
    val editSettings: ((AppSettings) -> AppSettings) -> Unit = { transform ->
        scope.launch { container.settings.edit(transform) }
    }

    Box(Modifier.fillMaxSize().background(ClaudroidTheme.colors.background)) {
        AnimatedContent(
            targetState = destination,
            transitionSpec = {
                fun level(value: String) = when {
                    value.startsWith("sub:") -> 2
                    value == SettingsDestination.ROOT.name -> 0
                    else -> 1
                }
                val forward = level(targetState) >= level(initialState)
                pageTransition(forward = forward, reduceMotion = reduceMotion)
            },
            label = "settings-page",
        ) { key ->
            val targetSub = key
                .takeIf { it.startsWith("sub:") }
                ?.removePrefix("sub:")
                ?.let { runCatching { SubPage.valueOf(it) }.getOrNull() }
            val targetPage = targetSub?.parent
                ?: SettingsDestination.fromKey(key).resolved(remoteHostId)
            // A single scroll container per page, keyed so each page keeps its own
            // scroll position and the activity line never fights the route transition.
            val scrollState = remember(key) {
                scrollStates.getOrPut(key) { ScrollState(0) }
            }
            val pageBackLabel = when {
                targetSub != null -> "返回${destinationTitle(targetPage)}"
                targetPage == SettingsDestination.ROOT -> "返回"
                else -> "返回设置"
            }
            when (targetSub) {
                SubPage.PERMISSIONS -> PermissionsPage(
                    settings = settings,
                    scrollState = scrollState,
                    backLabel = pageBackLabel,
                    onBack = { goBack() },
                    onSelect = { mode ->
                        scope.launch { container.settings.edit { it.copy(permissionMode = mode) } }
                    },
                )

                SubPage.ENGINE_LOGS -> EngineLogsPage(
                    logs = logs,
                    scrollState = scrollState,
                    backLabel = pageBackLabel,
                    onBack = { goBack() },
                    onClearLogs = { Logx.clear() },
                )

                SubPage.EXTRA_ENV -> EnvPage(
                    settings = settings,
                    scrollState = scrollState,
                    backLabel = pageBackLabel,
                    onBack = { goBack() },
                    onEdit = editSettings,
                )

                null -> when (targetPage) {
                    SettingsDestination.API -> ApiPage(
                        settings = settings,
                        loadingModels = loadingModels,
                        testingConnection = testingConnection,
                        modelError = modelError,
                        connectionMessage = connectionMessage,
                        connectionOk = connectionOk,
                        modelList = modelList,
                        scrollState = scrollState,
                        backLabel = pageBackLabel,
                        onBack = { goBack() },
                        onEdit = editSettings,
                        onApplyProvider = { preset ->
                            scope.launch { container.settings.edit { Providers.apply(it, preset) } }
                        },
                        onFetchModels = ::fetchModels,
                        onTestConnection = ::testConnection,
                        onPickSmall = { modelTarget = ModelTarget.SMALL },
                    )

                    SettingsDestination.TIERS -> TierPage(
                        settings = settings,
                        scrollState = scrollState,
                        backLabel = pageBackLabel,
                        onBack = { goBack() },
                        onSetTier = ::setActiveTier,
                        onSelectAuto = ::selectAutoModel,
                        onOpenTier = { tier -> tierSheet = tier },
                    )

                    SettingsDestination.ENGINE -> EnginePage(
                        settings = settings,
                        engineState = engineState,
                        usage = usage,
                        testingEngine = testingEngine,
                        turnBusy = turnBusy,
                        scrollState = scrollState,
                        backLabel = pageBackLabel,
                        onBack = { goBack() },
                        onEngineMode = { mode ->
                            scope.launch {
                                container.settings.edit { it.copy(engineMode = mode) }
                                if (mode != EngineMode.PROOT) container.engine.probeRoot()
                            }
                        },
                        onEdit = editSettings,
                        onInstall = { scope.launch { container.engine.install(force = true) } },
                        onCheckUpdate = {
                            scope.launch { container.engine.checkForUpdate(quiet = false) }
                        },
                        onSelfTest = {
                            if (!testingEngine) {
                                testingEngine = true
                                scope.launch {
                                    container.engine.selfTest()
                                    testingEngine = false
                                }
                            }
                        },
                        onProbeRoot = {
                            container.engine.probeRoot()
                            container.engine.rootProbeReport()
                        },
                        onRefreshNetwork = {
                            container.engine.ensureNetworkConfig(force = true)
                        },
                        onUninstall = { showUninstall = true },
                        onOpenPermissions = { openSub(SubPage.PERMISSIONS) },
                    )

                    SettingsDestination.LABS -> LabsPage(
                        settings = settings,
                        scrollState = scrollState,
                        backLabel = pageBackLabel,
                        onBack = { goBack() },
                        onEdit = editSettings,
                    )

                    SettingsDestination.APPEARANCE -> AppearancePage(
                        settings = settings,
                        scrollState = scrollState,
                        backLabel = pageBackLabel,
                        onBack = { goBack() },
                        onEdit = editSettings,
                    )

                    SettingsDestination.WORKSPACE -> WorkspacePage(
                        workspacePath = workspacePath,
                        usage = usage,
                        scrollState = scrollState,
                        backLabel = pageBackLabel,
                        onBack = { goBack() },
                        onOpenWorkspace = onOpenWorkspace,
                        onUninstall = { showUninstall = true },
                    )

                    SettingsDestination.HOSTS -> RemoteHostsPage(
                        container = container,
                        onBack = { goBack() },
                        onOpenHost = ::openHost,
                        onOpenFiles = { id -> openRemoteFiles(id, SettingsDestination.HOSTS) },
                    )

                    SettingsDestination.HOST -> {
                        val hostId = remoteHostId
                        if (hostId == null) {
                            RemoteHostsPage(
                                container = container,
                                onBack = { goBack() },
                                onOpenHost = ::openHost,
                                onOpenFiles = { id ->
                                    openRemoteFiles(id, SettingsDestination.HOSTS)
                                },
                            )
                        } else {
                            RemoteHostDetailPage(
                                container = container,
                                hostId = hostId,
                                onBack = { goBack() },
                                onOpenFiles = { id ->
                                    openRemoteFiles(id, SettingsDestination.HOST)
                                },
                                onOpenSession = onOpenSession,
                            )
                        }
                    }

                    SettingsDestination.FILES -> {
                        val hostId = remoteHostId
                        if (hostId == null) {
                            RemoteHostsPage(
                                container = container,
                                onBack = { goBack() },
                                onOpenHost = ::openHost,
                                onOpenFiles = { id ->
                                    openRemoteFiles(id, SettingsDestination.HOSTS)
                                },
                            )
                        } else {
                            RemoteFilesPage(
                                container = container,
                                hostId = hostId,
                                onBack = { goBack() },
                            )
                        }
                    }

                    SettingsDestination.BACKUP -> BackupPage(
                        container = container,
                        onBack = { goBack() },
                        scrollState = scrollState,
                        backLabel = pageBackLabel,
                    )

                    SettingsDestination.ADVANCED -> AdvancedPage(
                        settings = settings,
                        scrollState = scrollState,
                        backLabel = pageBackLabel,
                        onBack = { goBack() },
                        onEdit = editSettings,
                        onOpenEnv = { openSub(SubPage.EXTRA_ENV) },
                        onCompactSessions = { container.sessions.compactAll() },
                    )

                    SettingsDestination.ABOUT -> AboutPage(
                        appVersion = BuildConfig.VERSION_NAME,
                        versionCode = BuildConfig.VERSION_CODE,
                        logs = logs,
                        release = release,
                        releaseError = releaseError,
                        checkingRelease = checkingRelease,
                        testingEngine = testingEngine,
                        scope = scope,
                        scrollState = scrollState,
                        backLabel = pageBackLabel,
                        onBack = { goBack() },
                        onCheckRelease = { scope.launch { checkRelease() } },
                        onOpenRelease = { url -> openUrl(appContext, url) },
                        onSelfTest = { container.engine.selfTest() },
                        onTestingChange = { testingEngine = it },
                        onOpenLogs = { openSub(SubPage.ENGINE_LOGS) },
                        onOpenGallery = if (BuildConfig.DEBUG) {
                            { showGallery = true }
                        } else {
                            null
                        },
                    )

                    else -> RootPage(
                        settings = settings,
                        engineState = engineState,
                        scrollState = scrollState,
                        backLabel = pageBackLabel,
                        onBack = { goBack() },
                        onOpen = ::openPage,
                    )
                }
            }
        }

        // -------------------------------------------- sheets & dialogs (screen-level)
        modelTarget?.let { target ->
            val isDefault = target == ModelTarget.DEFAULT
            ModelListSheet(
                title = if (isDefault) "默认模型" else "小模型（可选）",
                description = if (isDefault) {
                    "未选择档位时使用；档位映射留空时也会回退到这里。"
                } else {
                    "留空时使用 Haiku 档位映射，再回退默认模型。"
                },
                models = modelList,
                current = if (isDefault) settings.model else settings.smallModel,
                emptyOption = if (isDefault) null else "留空（跟随 Haiku / 默认模型）",
                onSelect = { value ->
                    scope.launch {
                        container.settings.edit {
                            if (isDefault) it.copy(model = value) else it.copy(smallModel = value)
                        }
                    }
                },
                onDismiss = { modelTarget = null },
                frostedState = frostedState,
            )
        }

        tierSheet?.let { tier ->
            ModelListSheet(
                title = "${tier.label} 档位",
                description = "留空则使用官方默认/跟随默认模型。Anthropic 兼容网关会写入 " +
                    "ANTHROPIC_DEFAULT_${tier.name}_MODEL；OpenAI 兼容由内置代理按档位转发。",
                models = modelList,
                current = settings.tierModel(tier),
                emptyOption = "使用官方默认",
                onSelect = { value ->
                    scope.launch { container.settings.edit { it.withTierModel(tier, value) } }
                },
                onDismiss = { tierSheet = null },
                frostedState = frostedState,
            )
        }

        if (showUninstall) {
            SettingsGlassDialog(
                title = "卸载内置引擎",
                message = "将删除 Debian 容器与其中的 Claude Code 和工具（约 500MB）。会话记录默认保留；" +
                    "选择「全部删除」会同时清空工作区和会话。",
                onDismiss = { showUninstall = false },
                frostedState = frostedState,
            ) {
                PrimaryButton(
                    "仅卸载引擎",
                    {
                        showUninstall = false
                        scope.launch {
                            container.engine.uninstall(deleteWorkspace = false)
                            usage = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(ClaudroidTheme.spacing.xs))
                GhostButton(
                    "全部删除（含工作区与会话）",
                    {
                        showUninstall = false
                        scope.launch {
                            container.engine.uninstall(deleteWorkspace = true)
                            usage = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    destructive = true,
                )
                Spacer(Modifier.height(ClaudroidTheme.spacing.xs))
                GhostButton(
                    "取消",
                    { showUninstall = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (showGallery) {
            DesignGalleryScreen(onBack = { showGallery = false })
        }
    }
}

// ---------------------------------------------------------------- root
@Composable
internal fun RootPage(
    settings: AppSettings,
    engineState: EngineManager.State,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onOpen: (SettingsDestination) -> Unit,
) {
    SettingsScaffold(
        title = "设置",
        subtitle = "接口、模型与引擎都在本机，改动即时保存。",
        backLabel = backLabel,
        scrollState = scrollState,
        onBack = onBack,
    ) {
        ConfigHero(settings, engineState)
        SettingsSection("全部设置") {
            SettingsCard {
                RootEntries.forEach { destination ->
                    SettingsItem(
                        title = destinationTitle(destination),
                        subtitle = destinationSummary(destination, settings),
                        icon = destinationIcon(destination),
                        onClick = { onOpen(destination) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfigHero(
    settings: AppSettings,
    engineState: EngineManager.State,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val meta = listOf(
        settings.apiFlavor.label,
        settings.permissionMode.label,
        ThemeLabels.getOrElse(settings.themeMode) { ThemeLabels[0] },
        engineState.engineLabel(settings.engineMode),
    ).joinToString(" · ")
    SettingsCard(modifier = Modifier.padding(top = spacing.lg)) {
        Column(Modifier.fillMaxWidth().padding(vertical = spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "当前配置",
                        style = SettingsType.eyebrow,
                        color = colors.textTertiary,
                    )
                    Spacer(Modifier.height(spacing.xxs))
                    Text(
                        activeTierSummary(settings),
                        style = SettingsType.hero,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(spacing.sm))
                Box(
                    Modifier
                        .size(sizes.settingsConfigBadge)
                        .clip(shapes.fullShape)
                        .background(colors.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Sparkle,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(sizes.settingsConfigMark),
                    )
                }
            }
            Spacer(Modifier.height(spacing.sm))
            Text(
                meta,
                style = SettingsType.rowSubtitle,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------- API
@Composable
private fun ApiPage(
    settings: AppSettings,
    loadingModels: Boolean,
    testingConnection: Boolean,
    modelError: String?,
    connectionMessage: String?,
    connectionOk: Boolean,
    modelList: List<String>,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    onApplyProvider: (ProviderPreset) -> Unit,
    onFetchModels: () -> Unit,
    onTestConnection: () -> Unit,
    onPickSmall: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val spacing = ClaudroidTheme.spacing
    var showKey by remember { mutableStateOf(false) }
    val provider = activeProviderPreset(settings)
    SettingsScaffold(
        title = "接口与模型",
        subtitle = "Anthropic 与 OpenAI 兼容端点都支持；OpenAI 由内置代理转译。",
        backLabel = backLabel,
        scrollState = scrollState,
        onBack = onBack,
    ) {
        SettingsSection(
            "服务商预设",
            "点选后填好 Base URL、鉴权方式与默认模型；API Key 保持不变。",
        ) {
            SettingsCard {
                SettingsDropdown(
                    label = "服务商",
                    value = provider?.id ?: ProviderCustom,
                    // "自定义" is only a state, not a preset: listing it while a preset
                    // is active would make selecting it a no-op. It appears (and is
                    // selected) once the URL no longer matches a preset.
                    options = buildList {
                        if (provider == null) {
                            add(
                                SettingsOption(
                                    value = ProviderCustom,
                                    label = "自定义",
                                    description = "当前 Base URL 由手动填写",
                                )
                            )
                        }
                        Providers.all.forEach { preset ->
                            add(
                                SettingsOption(
                                    value = preset.id,
                                    label = preset.label,
                                    description = preset.baseUrl,
                                )
                            )
                        }
                    },
                    onSelect = { id ->
                        if (id != ProviderCustom) {
                            Providers.all.firstOrNull { it.id == id }?.let(onApplyProvider)
                        }
                    },
                )
            }
        }

        SettingsSection(
            "连接",
            "Anthropic 填网关根路径（不带 /v1）；OpenAI 兼容端点通常以 /v1 结尾。",
        ) {
            SettingsCard {
                SettingsDropdown(
                    label = "接口协议",
                    value = settings.apiFlavor.name,
                    options = ApiFlavor.entries.map { flavor ->
                        SettingsOption(
                            value = flavor.name,
                            label = flavor.label,
                            description = flavor.hint,
                        )
                    },
                    onSelect = { name ->
                        ApiFlavor.entries.firstOrNull { it.name == name }?.let { flavor ->
                            onEdit { it.copy(apiFlavor = flavor) }
                        }
                    },
                    helper = settings.apiFlavor.hint,
                )
                SettingsInput(
                    label = "Base URL",
                    value = settings.baseUrl,
                    onValueChange = { value -> onEdit { it.copy(baseUrl = value) } },
                    placeholder = if (settings.apiFlavor == ApiFlavor.OPENAI) {
                        "https://api.openai.com/v1"
                    } else {
                        "https://your-gateway（不带 /v1）"
                    },
                    helper = if (settings.apiFlavor == ApiFlavor.OPENAI) {
                        "OpenAI 兼容端点，通常以 /v1 结尾。"
                    } else {
                        "Anthropic 网关根路径，不要带 /v1。"
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                SettingsInput(
                    label = "API Key",
                    value = settings.apiKey,
                    onValueChange = { value -> onEdit { it.copy(apiKey = value) } },
                    placeholder = "sk-...",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (showKey) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        Text(
                            if (showKey) "隐藏" else "显示",
                            style = SettingsType.fieldLabel,
                            color = colors.textSecondary,
                            modifier = Modifier
                                .clip(shapes.smallShape)
                                .pressFeedback(shape = shapes.smallShape)
                                .quietClickable { showKey = !showKey }
                                .padding(horizontal = spacing.xs, vertical = spacing.xxs),
                        )
                    },
                )
                SettingsDropdown(
                    label = "Key 的传递方式",
                    value = settings.authStyle.name,
                    options = AuthStyle.entries.map { style ->
                        SettingsOption(
                            value = style.name,
                            label = style.label,
                            description = authStyleHint(style),
                        )
                    },
                    onSelect = { name ->
                        AuthStyle.entries.firstOrNull { it.name == name }?.let { style ->
                            onEdit { it.copy(authStyle = style) }
                        }
                    },
                    helper = authStyleHint(settings.authStyle),
                )
            }
        }

        SettingsSection(
            "模型",
            "默认模型原样传给 --model；要使用 CLI 自身默认模型，请在「模型档位」切换。",
        ) {
            SettingsCard {
                SettingsInput(
                    label = "默认模型",
                    value = settings.model,
                    onValueChange = { value -> onEdit { it.copy(model = value) } },
                    placeholder = "未选档位时原样传给 --model，如 auto/dfmodel[1m]",
                )
                SettingsInput(
                    label = "小模型（可选）",
                    value = settings.smallModel,
                    onValueChange = { value -> onEdit { it.copy(smallModel = value) } },
                    placeholder = "留空时使用 Haiku 档位映射，再回退默认模型",
                )
                if (modelList.isNotEmpty()) {
                    SettingsItem(
                        title = "从列表选择小模型",
                        subtitle = "已拉取 ${modelList.size} 个模型",
                        onClick = onPickSmall,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                GhostButton(
                    text = if (loadingModels) "拉取中…" else "拉取模型列表",
                    onClick = onFetchModels,
                    enabled = !loadingModels,
                    modifier = Modifier.weight(1f),
                )
                GhostButton(
                    text = if (testingConnection) "连接中…" else "测试连接",
                    onClick = onTestConnection,
                    enabled = !loadingModels && !testingConnection,
                    modifier = Modifier.weight(1f),
                )
            }
            modelError?.let { SettingsNote(it, tone = SettingsNoteTone.Danger) }
            connectionMessage?.let {
                SettingsNote(
                    it,
                    tone = if (connectionOk) SettingsNoteTone.Success else SettingsNoteTone.Danger,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- tiers
@Composable
private fun TierPage(
    settings: AppSettings,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onSetTier: (ModelTier?) -> Unit,
    onSelectAuto: () -> Unit,
    onOpenTier: (ModelTier) -> Unit,
) {
    val spacing = ClaudroidTheme.spacing
    val activeTier = settings.resolvedActiveTier
    val currentValue = when {
        settings.usesAutoModel -> AppSettings.AUTO_MODEL
        activeTier != null -> activeTier.name
        else -> TierDefault
    }
    SettingsScaffold(
        title = "模型档位",
        subtitle = "像 Magpie 一样先选档位，再由网关把档位映射到具体模型。",
        backLabel = backLabel,
        scrollState = scrollState,
        onBack = onBack,
    ) {
        SettingsSection(
            "当前档位",
            "「默认 / 路由组」会把「接口与模型」里填写的模型 ID 原样传给 --model。",
        ) {
            SettingsCard {
                SettingsDropdown(
                    label = "档位",
                    value = currentValue,
                    options = buildList {
                        add(SettingsOption(value = TierDefault, label = "默认 / 路由组"))
                        add(
                            SettingsOption(
                                value = AppSettings.AUTO_MODEL,
                                label = "CLI 默认（不指定模型）",
                                description = "不传 --model / ANTHROPIC_MODEL，使用 Claude Code 自身默认",
                            )
                        )
                        ModelTier.entries.forEach { tier ->
                            add(SettingsOption(value = tier.name, label = tier.label))
                        }
                    },
                    onSelect = { value ->
                        when (value) {
                            TierDefault -> onSetTier(null)
                            AppSettings.AUTO_MODEL -> onSelectAuto()
                            else -> ModelTier.entries.firstOrNull { it.name == value }?.let(onSetTier)
                        }
                    },
                    helper = if (settings.usesAutoModel) {
                        "CLI 默认 · 不传 --model / ANTHROPIC_MODEL，由 Claude Code 使用自身默认模型"
                    } else {
                        activeTierSummary(settings)
                    },
                )
            }
        }

        SettingsSection("档位映射", "留空 = 跟随默认模型。") {
            SettingsCard {
                ModelTier.entries.forEach { tier ->
                    SettingsItem(
                        title = "${tier.label} · ${tier.alias}",
                        subtitle = tierMappingLabel(settings, tier),
                        onClick = { onOpenTier(tier) },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- engine & permissions
@Composable
private fun EnginePage(
    settings: AppSettings,
    engineState: EngineManager.State,
    usage: EngineManager.StorageUsage?,
    testingEngine: Boolean,
    turnBusy: Boolean,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onEngineMode: (EngineMode) -> Unit,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    onInstall: () -> Unit,
    onCheckUpdate: () -> Unit,
    onSelfTest: () -> Unit,
    onProbeRoot: suspend () -> String,
    onRefreshNetwork: suspend () -> EngineManager.NetworkRefreshResult,
    onUninstall: () -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val probeScope = rememberCoroutineScope()
    // Root probe output belongs to this page only; leaving disposes it instead of
    // leaking a stale report into the next visit.
    var rootReport by remember { mutableStateOf<String?>(null) }
    var probing by remember { mutableStateOf(false) }
    // The proxy editor is a dialog because the stored value may contain credentials;
    // the row only shows a redacted label. It stays a sibling of the scaffold so the
    // in-window glass dialog is not constrained by the scrolling page column.
    var showProxyEditor by remember { mutableStateOf(false) }
    var refreshingNetwork by remember { mutableStateOf(false) }
    var networkNotice by remember { mutableStateOf<String?>(null) }
    var networkTone by remember { mutableStateOf(SettingsNoteTone.Neutral) }
    val rootStatus = when {
        engineState.rootGranted && engineState.chrootAvailable -> "root 已授权，chroot 可用"
        engineState.rootGranted -> "root 已授权，chroot 不可用（PRoot 降级）"
        else -> "未获得 root；不影响 PRoot 模式运行"
    }
    Box(Modifier.fillMaxSize()) {
        SettingsScaffold(
            title = "引擎与权限",
            subtitle = "内置官方 CLI；PRoot 免 root，有 root 时可用 chroot。",
            backLabel = backLabel,
            scrollState = scrollState,
            onBack = onBack,
        ) {
            SettingsSection(
                "Claude Code 引擎",
                "内置官方二进制，从 npm registry 跟随官方升级。",
            ) {
                SettingsCard {
                    SettingsItem(title = "已安装", value = engineState.installedVersion ?: "未安装")
                    SettingsItem(title = "官方最新", value = engineState.latestVersion ?: "未检查")
                    SettingsItem(title = "CPU 架构", value = engineState.arch ?: "未知")
                    SettingsItem(
                        title = "安装位置",
                        subtitle = engineState.jailPath ?: "尚未安装",
                    )
                    SettingsItem(
                        title = "运行方式",
                        subtitle = engineState.engineLabel(settings.engineMode),
                    )
                    SettingsItem(
                        title = "PRoot 组件",
                        value = if (engineState.prootAvailable) {
                            "已打包（无需 root）"
                        } else {
                            "缺失（请安装正式 APK）"
                        },
                    )
                    SettingsItem(
                        title = "存储占用",
                        subtitle = usage?.let {
                            "工作区 ${formatBytes(it.workspaceBytes)} · 会话 ${formatBytes(it.sessionBytes)}"
                        } ?: "安装引擎后可查看",
                        value = usage?.let { formatBytes(it.totalBytes) },
                    )
                    SettingsDropdown(
                        label = "引擎模式",
                        value = settings.engineMode.name,
                        enabled = engineState.phase != EngineManager.Phase.Working,
                        options = EngineMode.entries.map { mode ->
                            SettingsOption(
                                value = mode.name,
                                label = mode.label,
                                description = mode.hint,
                            )
                        },
                        onSelect = { name ->
                            EngineMode.entries.firstOrNull { it.name == name }?.let(onEngineMode)
                        },
                        helper = settings.engineMode.hint,
                    )
                }
                if (engineState.phase == EngineManager.Phase.Working) {
                    Spacer(Modifier.height(spacing.sm))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(sizes.settingsProgressTrack)
                            .clip(shapes.fullShape)
                            .background(colors.surfaceRaised),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(engineState.fraction.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(colors.accent),
                        )
                    }
                    Spacer(Modifier.height(spacing.xs))
                    Text(
                        "${engineState.stage} ${engineState.detail}",
                        style = SettingsType.rowSubtitle,
                        color = colors.textSecondary,
                    )
                }
                engineState.error?.let { error ->
                    SettingsNote(
                        "$error\n可点「升级 / 重装」重试，或检查网络后再试。",
                        tone = SettingsNoteTone.Danger,
                    )
                }
            }

            SettingsSection(
                "安装与维护",
                "切换模式后需要点「升级 / 重装」，引擎才会装到对应位置。",
            ) {
                SettingsCard {
                    SettingsItem(
                        title = if (engineState.installedVersion == null) "安装 CLI" else "升级 / 重装",
                        subtitle = "从 npm registry 安装官方二进制",
                        enabled = engineState.phase != EngineManager.Phase.Working,
                        onClick = onInstall,
                    )
                    SettingsItem(
                        title = "检查更新",
                        subtitle = "查询 npm registry 的官方最新版本",
                        enabled = engineState.phase != EngineManager.Phase.Working,
                        onClick = onCheckUpdate,
                    )
                    SettingsItem(
                        title = "运行自检",
                        subtitle = "检查 CLI、PRoot/chroot、路径与工作区",
                        value = if (testingEngine) "进行中" else null,
                        enabled = !testingEngine,
                        onClick = onSelfTest,
                    )
                    SettingsItem(
                        title = "卸载引擎",
                        subtitle = "删除容器与 CLI；会话默认保留",
                        destructive = true,
                        // A chat turn does not move `phase` to Working, so it must be
                        // checked separately: uninstall would otherwise delete the jail
                        // under a live CLI.
                        enabled = engineState.installedVersion != null &&
                            engineState.phase != EngineManager.Phase.Working &&
                            !turnBusy,
                        onClick = onUninstall,
                    )
                }
                engineState.selfTest?.let { CodeCard(it, label = "SELFTEST") }
            }

            SettingsSection(
                "网络",
                "留空自动使用系统代理。Clash 等按应用分流的 VPN 不会覆盖本应用：" +
                    "把本应用加入 VPN 的分流列表，或在这里填它的 HTTP 代理端口" +
                    "（Clash 默认 7890）。仅支持 HTTP/HTTPS。",
            ) {
                SettingsCard {
                    SettingsItem(
                        title = "网络代理",
                        subtitle = "留空自动跟随系统代理",
                        value = networkProxyLabel(settings.networkProxy),
                        onClick = { showProxyEditor = true },
                    )
                    SettingsItem(
                        title = if (refreshingNetwork) "正在刷新网络配置…" else "刷新网络配置",
                        subtitle = "把当前网络的 DNS 写入容器；网络切换后也会自动刷新",
                        icon = AppIcons.Refresh,
                        value = if (refreshingNetwork) "进行中" else null,
                        enabled = !refreshingNetwork,
                        onClick = {
                            if (!refreshingNetwork) {
                                refreshingNetwork = true
                                networkNotice = null
                                probeScope.launch {
                                    runCatching { onRefreshNetwork() }
                                        .onSuccess { result ->
                                            networkNotice = if (result.changed) {
                                                "已更新：${result.dns}"
                                            } else {
                                                result.message
                                            }
                                            networkTone = if (result.changed) {
                                                SettingsNoteTone.Success
                                            } else {
                                                SettingsNoteTone.Neutral
                                            }
                                        }
                                        .onFailure { error ->
                                            networkNotice =
                                                "刷新失败：${error.message ?: "未知错误"}。" +
                                                    "请检查网络后重试；若引擎尚未安装，请先完成安装。"
                                            networkTone = SettingsNoteTone.Danger
                                        }
                                    refreshingNetwork = false
                                }
                            }
                        },
                    )
                }
                networkNotice?.let { SettingsNote(it, tone = networkTone) }
            }

            SettingsSection("Root 与权限") {
                SettingsCard {
                    SettingsItem(
                        title = "Root 授权",
                        subtitle = rootStatus,
                        trailing = {
                            GhostButton(
                                if (engineState.rootGranted) "重新检查" else "申请授权",
                                {
                                    if (!probing) {
                                        probing = true
                                        rootReport = "检查中…"
                                        probeScope.launch {
                                            rootReport = runCatching { onProbeRoot() }
                                                .getOrElse { "检查失败：${it.message ?: "未知错误"}" }
                                            probing = false
                                        }
                                    }
                                },
                                enabled = !probing,
                            )
                        },
                    )
                    SettingsItem(
                        title = "权限模式",
                        subtitle = "${settings.permissionMode.label} · 点击选择 CLI 的工具权限",
                        onClick = onOpenPermissions,
                    )
                }
                rootReport?.let { CodeCard(it, label = "ROOT PROBE") }
                SettingsNote(
                    "Root 模式会把 /system、/data、/sdcard 挂载进容器；只在需要修改系统时使用。",
                    tone = SettingsNoteTone.Danger,
                )
            }
        }

        if (showProxyEditor) {
            var proxyText by remember { mutableStateOf(settings.networkProxy) }
            val proxyError = validateNetworkProxy(proxyText)
            SettingsGlassDialog(
                title = "网络代理",
                message = "留空自动使用系统代理；仅支持 HTTP/HTTPS。",
                onDismiss = { showProxyEditor = false },
                frostedState = rememberPageGlass(),
            ) {
                SettingsInput(
                    label = "代理地址",
                    value = proxyText,
                    onValueChange = { proxyText = it },
                    placeholder = "http://127.0.0.1:7890",
                    helper = "可带端口与凭据；Clash 请填混合端口（默认 7890）",
                    error = proxyError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = true,
                )
                Spacer(Modifier.height(spacing.md))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GhostButton("取消", { showProxyEditor = false })
                    Spacer(Modifier.width(spacing.xs))
                    PrimaryButton(
                        "保存",
                        {
                            onEdit { it.copy(networkProxy = proxyText.trim()) }
                            showProxyEditor = false
                        },
                        enabled = proxyError == null,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- appearance
@Composable
private fun AppearancePage(
    settings: AppSettings,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    SettingsScaffold(
        title = "外观",
        subtitle = "整页跟随系统或固定浅色/深色；没有纯黑和蓝灰。",
        backLabel = backLabel,
        scrollState = scrollState,
        onBack = onBack,
    ) {
        SettingsSection("主题", "切换后立即生效，不会重建正在进行的对话。") {
            SettingsCard {
                SettingsDropdown(
                    label = "主题模式",
                    value = settings.themeMode.coerceIn(0, ThemeLabels.lastIndex).toString(),
                    options = ThemeLabels.mapIndexed { index, label ->
                        SettingsOption(value = index.toString(), label = label)
                    },
                    onSelect = { value ->
                        value.toIntOrNull()?.let { index ->
                            onEdit { it.copy(themeMode = index) }
                        }
                    },
                )
            }
        }

        SettingsSection(
            "玻璃与模糊",
            "切换后立即生效。「关」或关闭玻璃效果会降级为半透明实色面板；低/中/高对应不同的背景模糊半径。",
        ) {
            SettingsCard {
                SettingsItem(
                    title = "玻璃效果",
                    subtitle = "关闭或低内存设备上使用半透明实色 + 1dp 描边，更省电也更清晰",
                    trailing = {
                        LiquidToggle(settings.glassEffect) { enabled ->
                            onEdit { it.copy(glassEffect = enabled) }
                        }
                    },
                )
                SettingsDropdown(
                    label = "模糊强度",
                    value = settings.blurLevel.coerceIn(0, BlurLabels.lastIndex).toString(),
                    options = BlurLabels.mapIndexed { index, label ->
                        SettingsOption(value = index.toString(), label = label)
                    },
                    onSelect = { value ->
                        value.toIntOrNull()?.let { level ->
                            onEdit { it.copy(blurLevel = level) }
                        }
                    },
                )
            }
        }

        SettingsSection("界面密度", "影响对话列表与会话抽屉的行距和字号；切换后立即生效。") {
            SettingsCard {
                SettingsDropdown(
                    label = "界面密度",
                    value = settings.uiDensity.name,
                    options = UiDensity.entries.map { density ->
                        SettingsOption(value = density.name, label = density.label)
                    },
                    onSelect = { value ->
                        UiDensity.entries.firstOrNull { it.name == value }?.let { next ->
                            onEdit { it.copy(uiDensity = next) }
                        }
                    },
                )
            }
        }

        SettingsSection("动效与触感", "动效跟随系统的无障碍开关；触感反馈单独保存。") {
            SettingsCard {
                SettingsItem(
                    title = "界面动效",
                    subtitle = "系统开启「移除动画」时自动减弱",
                    value = if (reduceMotion) "已减弱" else "完整",
                )
                SettingsItem(
                    title = "触感反馈",
                    subtitle = "点击模型、发送、附件、会话和设置项时轻振；部分系统关闭触感后不再振动",
                    trailing = {
                        LiquidToggle(settings.hapticsEnabled) { enabled ->
                            onEdit { it.copy(hapticsEnabled = enabled) }
                        }
                    },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- labs / experiments
@Composable
private fun LabsPage(
    settings: AppSettings,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
) {
    SettingsScaffold(
        title = "功能与实验",
        subtitle = "对应 Claude Code 的实验特性；部分在 headless 模式下受限。",
        backLabel = backLabel,
        scrollState = scrollState,
        onBack = onBack,
    ) {
        SettingsSection("实验开关", "写入对应的 CLAUDE_CODE_* 环境变量。") {
            SettingsCard {
                LabSwitch(
                    title = "Agent teams（实验）",
                    subtitle = "多代理协作；headless 下队友无法真正启动，仅写入环境变量。",
                    checked = settings.agentTeams,
                    onChange = { on -> onEdit { it.copy(agentTeams = on) } },
                )
                LabSwitch(
                    title = "Workflows",
                    subtitle = "允许模型编排多步工作流。",
                    checked = settings.workflows,
                    onChange = { on -> onEdit { it.copy(workflows = on) } },
                )
                LabSwitch(
                    title = "Auto memory",
                    subtitle = "让模型维护跨会话记忆文件。",
                    checked = settings.autoMemory,
                    onChange = { on -> onEdit { it.copy(autoMemory = on) } },
                )
                LabSwitch(
                    title = "Background tasks",
                    subtitle = "允许后台任务继续运行。",
                    checked = settings.backgroundTasks,
                    onChange = { on -> onEdit { it.copy(backgroundTasks = on) } },
                )
                LabSwitch(
                    title = "Extended thinking",
                    subtitle = "在支持的模型上启用扩展思考。",
                    checked = settings.extendedThinking,
                    onChange = { on -> onEdit { it.copy(extendedThinking = on) } },
                )
            }
        }

        SettingsSection("推理强度", "AUTO 时不传该参数，沿用官方默认。") {
            SettingsCard {
                SettingsDropdown(
                    label = "Effort",
                    value = settings.effort.name,
                    options = EffortLevel.entries.map { level ->
                        SettingsOption(value = level.name, label = level.label)
                    },
                    onSelect = { name ->
                        EffortLevel.entries.firstOrNull { it.name == name }?.let { level ->
                            onEdit { it.copy(effort = level) }
                        }
                    },
                    helper = settings.effort.hint,
                )
            }
        }

        SettingsSection("子代理与分类器模型", "留空 = 继承主模型 / 官方默认。") {
            SettingsCard {
                SettingsInput(
                    label = "子代理模型（subagentModel）",
                    value = settings.subagentModel,
                    onValueChange = { value -> onEdit { it.copy(subagentModel = value) } },
                    placeholder = "留空 = 继承主模型，例如 claude-haiku-4-5",
                )
                SettingsInput(
                    label = "Auto 权限分类器模型（autoModeModel）",
                    value = settings.autoModeModel,
                    onValueChange = { value -> onEdit { it.copy(autoModeModel = value) } },
                    placeholder = "留空 = 使用官方默认分类器",
                    helper = "仅供 auto 权限分类器使用，不是对话主模型；网关需支持该模型。",
                )
            }
        }
    }
}

@Composable
private fun LabSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SettingsItem(
        title = title,
        subtitle = subtitle,
        trailing = { LiquidToggle(checked, onCheckedChange = onChange) },
    )
}

// ---------------------------------------------------------------- workspace
@Composable
private fun WorkspacePage(
    workspacePath: String,
    usage: EngineManager.StorageUsage?,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onOpenWorkspace: () -> Unit,
    onUninstall: () -> Unit,
) {
    SettingsScaffold(
        title = "工作区",
        subtitle = "Claude 在容器内把这里映射为 /work。",
        backLabel = backLabel,
        scrollState = scrollState,
        onBack = onBack,
    ) {
        SettingsSection("存储与清理", "工作区里的文件可以直接预览、分享或交给其他应用打开。") {
            SettingsCard {
                SettingsItem(
                    title = "打开工作区",
                    subtitle = workspacePath,
                    onClick = onOpenWorkspace,
                )
                SettingsItem(
                    title = "存储占用",
                    subtitle = usage?.let {
                        "工作区 ${formatBytes(it.workspaceBytes)} · 会话 ${formatBytes(it.sessionBytes)}"
                    } ?: "安装引擎后可查看",
                    value = usage?.let { formatBytes(it.totalBytes) },
                )
                SettingsItem(
                    title = "清理 / 卸载",
                    subtitle = "可仅卸载引擎，或连同工作区与会话一起删除",
                    onClick = onUninstall,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- advanced
@Composable
private fun AdvancedPage(
    settings: AppSettings,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
    onOpenEnv: () -> Unit,
    onCompactSessions: suspend () -> Int,
) {
    val scope = rememberCoroutineScope()
    var compacting by remember { mutableStateOf(false) }
    var compactNotice by remember { mutableStateOf<String?>(null) }
    var compactTone by remember { mutableStateOf(SettingsNoteTone.Neutral) }
    SettingsScaffold(
        title = "高级",
        subtitle = "一般不需要改动；排障时可用。",
        backLabel = backLabel,
        scrollState = scrollState,
        onBack = onBack,
    ) {
        SettingsSection("更新", "每次打开 App 查询 npm registry。") {
            SettingsCard {
                SettingsItem(
                    title = "启动时自动检查更新",
                    subtitle = "关闭后仍可在「引擎与权限」手动检查",
                    trailing = {
                        LiquidToggle(settings.autoUpdate) { on ->
                            onEdit { it.copy(autoUpdate = on) }
                        }
                    },
                )
            }
        }

        SettingsSection("系统提示词", "追加到官方系统提示词末尾，下一轮对话生效。") {
            SettingsCard {
                SettingsInput(
                    label = "追加系统提示词",
                    value = settings.extraSystemPrompt,
                    onValueChange = { value -> onEdit { it.copy(extraSystemPrompt = value) } },
                    placeholder = "例如：这台机器已 root，优先用 /data/adb 下的路径",
                    singleLine = false,
                )
            }
        }

        SettingsSection("环境变量") {
            val lines = settings.extraEnv.lines().count { it.isNotBlank() }
            SettingsCard {
                SettingsItem(
                    title = "额外环境变量",
                    subtitle = if (lines == 0) "未设置" else "已设置 $lines 条 · 点击编辑",
                    onClick = onOpenEnv,
                )
            }
        }

        SettingsSection("工作目录", "本机 CLI 的工作目录；留空使用默认。") {
            var workDirDraft by remember(settings.claudeWorkDir) {
                mutableStateOf(settings.claudeWorkDir)
            }
            val workDirError = validateClaudeWorkDir(workDirDraft)
            SettingsCard {
                SettingsInput(
                    label = "Claude 工作目录",
                    value = workDirDraft,
                    onValueChange = { value ->
                        workDirDraft = value
                        // Only persist a value the engine can actually resolve. The
                        // resolver maps absolute paths back to the workspace root, so
                        // saving one would silently discard what the user typed.
                        if (validateClaudeWorkDir(value) == null) {
                            onEdit { it.copy(claudeWorkDir = value.trim()) }
                        }
                    },
                    placeholder = "例如 projects/api",
                    helper = "工作区内的相对目录；留空 = /work（工作区根目录）。",
                    error = workDirError,
                )
            }
        }

        SettingsSection("运行限制", "0 = 使用 Claude Code 默认值。") {
            SettingsCard {
                SettingsInput(
                    label = "最大轮数（0 = 默认）",
                    value = if (settings.maxTurns == 0) "" else settings.maxTurns.toString(),
                    onValueChange = { value ->
                        val turns = value.filter { it.isDigit() }.toIntOrNull() ?: 0
                        onEdit { it.copy(maxTurns = turns) }
                    },
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        }

        SettingsSection("会话", "本机会话的整理策略；远程会话不受影响。") {
            SettingsCard {
                SettingsInput(
                    label = "历史会话压缩（天，0 = 关闭）",
                    value = if (settings.sessionCompressDays == 0) {
                        ""
                    } else {
                        settings.sessionCompressDays.toString()
                    },
                    onValueChange = { value ->
                        val days = value.filter { it.isDigit() }.take(3).toIntOrNull() ?: 0
                        onEdit { it.copy(sessionCompressDays = days) }
                    },
                    placeholder = "30",
                    helper = "闲置多少天后压缩本机会话（移除思考过程），0 = 关闭。",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                SettingsItem(
                    title = if (compacting) "正在压缩…" else "立即压缩历史会话",
                    subtitle = "移除思考过程并压缩本机会话；远程会话不受影响",
                    icon = AppIcons.Layers,
                    value = if (compacting) "进行中" else null,
                    enabled = !compacting,
                    onClick = {
                        if (!compacting) {
                            compacting = true
                            compactNotice = null
                            scope.launch {
                                try {
                                    val count = onCompactSessions()
                                    compactNotice = if (count == 0) {
                                        "没有需要压缩的历史会话。"
                                    } else {
                                        "已压缩 $count 个历史会话。"
                                    }
                                    compactTone = if (count == 0) {
                                        SettingsNoteTone.Neutral
                                    } else {
                                        SettingsNoteTone.Success
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Throwable) {
                                    compactNotice =
                                        "压缩失败：${e.message ?: "未知错误"}。可以稍后重试。"
                                    compactTone = SettingsNoteTone.Danger
                                } finally {
                                    compacting = false
                                }
                            }
                        }
                    },
                )
            }
            compactNotice?.let { SettingsNote(it, tone = compactTone) }
        }
    }
}

// ---------------------------------------------------------------- about
@Composable
private fun AboutPage(
    appVersion: String,
    versionCode: Int,
    logs: List<String>,
    release: AppRelease?,
    releaseError: String?,
    checkingRelease: Boolean,
    testingEngine: Boolean,
    scope: CoroutineScope,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onCheckRelease: () -> Unit,
    onOpenRelease: (String) -> Unit,
    onSelfTest: suspend () -> String,
    onTestingChange: (Boolean) -> Unit,
    onOpenLogs: () -> Unit,
    onOpenGallery: (() -> Unit)? = null,
) {
    val sizes = ClaudroidTheme.sizes
    // The self-test output belongs to this page: leaving 关于 discards it instead of
    // leaking a stale report into the next visit. The coroutine still uses the shell
    // scope so the shared "testing" flag clears even if the page is left mid-run.
    var aboutSelfTest by remember { mutableStateOf<String?>(null) }
    SettingsScaffold(
        title = "关于",
        subtitle = "版本、发布与诊断信息。",
        backLabel = backLabel,
        scrollState = scrollState,
        onBack = onBack,
    ) {
        SettingsSection("版本与发布") {
            SettingsCard {
                SettingsItem(
                    title = "应用版本",
                    value = "Claudroid $appVersion（$versionCode）",
                )
                SettingsItem(
                    title = "后端",
                    subtitle = "Claude Code CLI（官方 npm 发布物）",
                )
                val latest = release
                val status = latest?.let { ReleaseCheck.status(appVersion, it.tag) }
                when {
                    latest != null -> SettingsItem(
                        title = "最新发布",
                        subtitle = "v${latest.tag} · " + when (status) {
                            ReleaseStatus.UP_TO_DATE -> "已是最新"
                            ReleaseStatus.UPDATE_AVAILABLE -> "有新版本可下载"
                            ReleaseStatus.DEV_BUILD -> "当前是本地构建"
                            null -> ""
                        },
                        onClick = { onOpenRelease(latest.url) },
                        value = if (status == ReleaseStatus.UPDATE_AVAILABLE) "下载" else "发布页",
                    )
                    checkingRelease -> SettingsItem(
                        title = "最新发布",
                        subtitle = "正在检查…",
                    )
                    else -> SettingsItem(
                        title = "检查发布版本",
                        subtitle = "网络不可用时可以重试，或直接打开项目 Release 页",
                        onClick = onCheckRelease,
                    )
                }
            }
            releaseError?.let { error ->
                SettingsNote(
                    "无法连接 GitHub：$error。可以重试，或手动打开项目的 Release 页。",
                )
            }
        }

        SettingsSection("诊断", "安装、启动与工具调用的原始输出。") {
            SettingsCard {
                SettingsItem(
                    title = "引擎日志（${logs.size}）",
                    subtitle = "完整日志、复制与排查",
                    onClick = onOpenLogs,
                )
                SettingsItem(
                    title = "运行自检",
                    subtitle = if (testingEngine) {
                        "正在检查 CLI、架构与路径…"
                    } else {
                        "检查 CLI、PRoot/chroot 与工作区"
                    },
                    value = if (testingEngine) "进行中" else null,
                    enabled = !testingEngine,
                    onClick = {
                        onTestingChange(true)
                        scope.launch {
                            aboutSelfTest = onSelfTest()
                            onTestingChange(false)
                        }
                    },
                )
            }
            aboutSelfTest?.let {
                CodeCard(
                    it,
                    label = "SELFTEST",
                    maxHeight = sizes.settingsSelfTestMaxHeight,
                )
            }
        }

        // Debug builds only: the shell passes null in release, so the row never exists
        // for users (and no saved route can point at the gallery).
        if (onOpenGallery != null) {
            SettingsSection("开发", "仅调试构建可见的设计参考。") {
                SettingsCard {
                    SettingsItem(
                        title = "设计画廊",
                        subtitle = "颜色、圆角、间距、设置组件与玻璃材质样例",
                        icon = AppIcons.Palette,
                        onClick = onOpenGallery,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- third level
@Composable
private fun PermissionsPage(
    settings: AppSettings,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onSelect: (PermissionMode) -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    SettingsScaffold(
        title = "权限模式",
        subtitle = "--permission-mode 决定 Claude 能直接执行哪些工具；修改后下一轮对话生效。",
        backLabel = backLabel,
        scrollState = scrollState,
        onBack = onBack,
    ) {
        SettingsSection("模式", "没有交互式宿主时，需要批准的工具调用会被直接拒绝。") {
            SettingsCard {
                PermissionMode.entries.forEach { mode ->
                    SettingsItem(
                        title = mode.label,
                        subtitle = mode.hint,
                        selected = settings.permissionMode == mode,
                        trailing = if (settings.permissionMode == mode) {
                            {
                                Icon(
                                    AppIcons.Check,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(sizes.settingsCheckIcon),
                                )
                            }
                        } else {
                            null
                        },
                        onClick = { onSelect(mode) },
                        // The mode hints are the point of this page; do not clip AUTO's
                        // classifier explanation at the ordinary two-line row cap.
                        subtitleMaxLines = 4,
                    )
                }
            }
        }
        SettingsSection("关于「自动」") {
            SettingsNote(
                "OpenAI 兼容代理与多数第三方网关没有分类器；可在「功能与实验 → Auto 权限分类器模型」指定，" +
                    "或改用「自动改文件」「完全放行」。",
            )
        }
    }
}

@Composable
private fun EngineLogsPage(
    logs: List<String>,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onClearLogs: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val pageGlass = rememberPageGlass()
    val clipboard = LocalClipboardManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1200)
            copied = false
        }
    }
    val visible = remember(logs, query) { filterLogLines(logs, query) }
    val text = when {
        logs.isEmpty() -> "暂无日志"
        visible.isEmpty() -> "没有匹配的日志"
        else -> visible.joinToString("\n")
    }
    SettingsScaffold(
        title = "引擎日志",
        subtitle = "安装、启动与工具调用的原始输出，保留最近 600 行。",
        backLabel = backLabel,
        scrollState = scrollState,
        onBack = onBack,
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                if (logs.isNotEmpty()) {
                    GlassIconButton(
                        icon = if (copied) AppIcons.Check else AppIcons.Copy,
                        label = "复制全部",
                        onClick = {
                            clipboard.setText(AnnotatedString(logs.joinToString("\n")))
                            copied = true
                        },
                        frostedState = pageGlass,
                        size = sizes.chromeButton,
                        iconSize = sizes.chromeIcon,
                        tint = colors.textSecondary,
                    )
                    GlassIconButton(
                        icon = AppIcons.Trash,
                        label = "清空日志",
                        onClick = {
                            query = ""
                            onClearLogs()
                        },
                        frostedState = pageGlass,
                        size = sizes.chromeButton,
                        iconSize = sizes.chromeIcon,
                        tint = colors.textSecondary,
                    )
                }
            }
        },
    ) {
        if (logs.isNotEmpty()) {
            SettingsSection("过滤", "按关键字过滤日志，不区分大小写。") {
                SettingsCard {
                    SettingsInput(
                        label = "关键字",
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "例如 install、proot",
                        singleLine = true,
                    )
                }
                Text(
                    if (query.isBlank()) {
                        "${logs.size} 行"
                    } else {
                        "${visible.size} / ${logs.size} 行"
                    },
                    style = SettingsType.rowSubtitle,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(start = spacing.xxs, top = spacing.xxs),
                )
            }
        }
        SettingsSection("输出", "右上角可复制全部或清空日志。") {
            CodeCard(
                text,
                label = "ENGINE LOG",
                maxHeight = sizes.settingsCodeMaxHeight,
            )
        }
    }
}

@Composable
private fun EnvPage(
    settings: AppSettings,
    scrollState: ScrollState,
    backLabel: String,
    onBack: () -> Unit,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
) {
    SettingsScaffold(
        title = "环境变量",
        subtitle = "每行 KEY=VALUE，写入 CLI 进程环境；修改即时保存，下一轮对话生效。",
        backLabel = backLabel,
        scrollState = scrollState,
        onBack = onBack,
    ) {
        SettingsSection("额外环境变量") {
            SettingsCard {
                SettingsInput(
                    label = "KEY=VALUE（每行一条）",
                    value = settings.extraEnv,
                    onValueChange = { value -> onEdit { it.copy(extraEnv = value) } },
                    placeholder = "ANTHROPIC_CUSTOM_HEADERS=X-Foo: bar",
                    helper = "不要在这里重复填写 API Key；Key 由「接口与模型」单独管理。",
                    singleLine = false,
                )
            }
        }
        SettingsSection("优先级") {
            SettingsNote(
                "这里写的同名 KEY 会覆盖「功能与实验」自动写入的 CLAUDE_CODE_* 变量。",
            )
        }
    }
}

/** Quiet byte label shared by the engine and workspace storage rows. */
private fun formatBytes(value: Long): String = when {
    value >= 1L shl 30 -> "%.1f GB".format(value.toDouble() / (1L shl 30))
    value >= 1L shl 20 -> "%.0f MB".format(value.toDouble() / (1L shl 20))
    value >= 1L shl 10 -> "%.0f KB".format(value.toDouble() / (1L shl 10))
    else -> "$value B"
}

/** Release links are untrusted strings; a malformed URL must not crash the page. */
private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

// ---------------------------------------------------------------- previews
@Preview(
    name = "设置首页 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "设置首页 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsRootPreview() {
    GlassPreviewHost {
        RootPage(
            settings = AppSettings(model = "auto/dfmodel[1m]"),
            engineState = EngineManager.State(prootAvailable = true),
            scrollState = rememberScrollState(),
            backLabel = "返回",
            onBack = {},
            onOpen = {},
        )
    }
}

@Preview(
    name = "接口与模型 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "接口与模型 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsApiPreview() {
    GlassPreviewHost {
        ApiPage(
            settings = AppSettings(),
            loadingModels = false,
            testingConnection = false,
            modelError = null,
            connectionMessage = "连接成功 · 12 个可用模型",
            connectionOk = true,
            modelList = listOf("claude-sonnet-4-5", "claude-haiku-4-5"),
            scrollState = rememberScrollState(),
            backLabel = "返回设置",
            onBack = {},
            onEdit = {},
            onApplyProvider = {},
            onFetchModels = {},
            onTestConnection = {},
            onPickSmall = {},
        )
    }
}

@Preview(
    name = "模型档位 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "模型档位 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsTiersPreview() {
    GlassPreviewHost {
        TierPage(
            settings = AppSettings(
                activeTier = ModelTier.SONNET.name,
                sonnetModel = "claude-sonnet-4-5",
            ),
            scrollState = rememberScrollState(),
            backLabel = "返回设置",
            onBack = {},
            onSetTier = {},
            onSelectAuto = {},
            onOpenTier = {},
        )
    }
}

@Preview(
    name = "引擎与权限 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "引擎与权限 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsEnginePreview() {
    GlassPreviewHost {
        EnginePage(
            settings = AppSettings(),
            engineState = EngineManager.State(
                installedVersion = "2.1.0",
                latestVersion = "2.1.2",
                arch = "x86_64",
                jailPath = "/data/user/0/app.claudroid/files/engine/jail",
                prootAvailable = true,
                rootGranted = false,
            ),
            usage = EngineManager.StorageUsage(1L shl 30, 24L shl 20, 8L shl 20),
            testingEngine = false,
            turnBusy = false,
            scrollState = rememberScrollState(),
            backLabel = "返回设置",
            onBack = {},
            onEngineMode = {},
            onEdit = {},
            onInstall = {},
            onCheckUpdate = {},
            onSelfTest = {},
            onProbeRoot = { "PRoot 可用；未请求 Root。" },
            onRefreshNetwork = {
                EngineManager.NetworkRefreshResult(
                    changed = false,
                    skipped = true,
                    dns = "",
                    message = "引擎尚未安装，网络配置会在安装完成后写入",
                )
            },
            onUninstall = {},
            onOpenPermissions = {},
        )
    }
}

@Preview(
    name = "外观 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "外观 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsAppearancePreview() {
    GlassPreviewHost {
        AppearancePage(
            settings = AppSettings(themeMode = 1),
            scrollState = rememberScrollState(),
            backLabel = "返回设置",
            onBack = {},
            onEdit = {},
        )
    }
}

@Preview(
    name = "功能与实验 · 浅色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "功能与实验 · 深色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsLabsPreview() {
    GlassPreviewHost {
        LabsPage(
            settings = AppSettings(
                agentTeams = true,
                autoMemory = false,
                effort = EffortLevel.HIGH,
                subagentModel = "claude-haiku-4-5",
            ),
            scrollState = rememberScrollState(),
            backLabel = "返回设置",
            onBack = {},
            onEdit = {},
        )
    }
}

@Preview(
    name = "工作区 · 浅色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "工作区 · 深色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsWorkspacePreview() {
    GlassPreviewHost {
        WorkspacePage(
            workspacePath = "/data/user/0/app.claudroid/files/workspace",
            usage = EngineManager.StorageUsage(1L shl 30, 24L shl 20, 8L shl 20),
            scrollState = rememberScrollState(),
            backLabel = "返回设置",
            onBack = {},
            onOpenWorkspace = {},
            onUninstall = {},
        )
    }
}

@Preview(
    name = "高级 · 浅色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "高级 · 深色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsAdvancedPreview() {
    GlassPreviewHost {
        AdvancedPage(
            settings = AppSettings(
                autoUpdate = false,
                extraSystemPrompt = "这台机器已 root，优先用 /data/adb 下的路径",
                extraEnv = "ANTHROPIC_CUSTOM_HEADERS=X-Foo: bar\nHTTPS_PROXY=http://127.0.0.1:7890",
                maxTurns = 12,
            ),
            scrollState = rememberScrollState(),
            backLabel = "返回设置",
            onBack = {},
            onEdit = {},
            onOpenEnv = {},
            onCompactSessions = { 0 },
        )
    }
}

@Preview(
    name = "关于 · 浅色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "关于 · 深色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsAboutPreview() {
    GlassPreviewHost {
        AboutPage(
            appVersion = "0.1.0",
            versionCode = 1000,
            logs = listOf(
                "2026-12-12 10:00:00 engine: ready",
                "2026-12-12 10:00:01 cli: 2.1.0 (x86_64)",
                "2026-12-12 10:00:02 workspace: /data/user/0/app.claudroid/files/workspace",
            ),
            release = AppRelease(
                tag = "0.1.0",
                url = "https://github.com/Yousaling0624/claudroid/releases",
            ),
            releaseError = null,
            checkingRelease = false,
            testingEngine = false,
            scope = rememberCoroutineScope(),
            scrollState = rememberScrollState(),
            backLabel = "返回设置",
            onBack = {},
            onCheckRelease = {},
            onOpenRelease = {},
            onSelfTest = { "SELFTEST\nPRoot: ok\nchroot: unavailable" },
            onTestingChange = {},
            onOpenLogs = {},
        )
    }
}

@Preview(
    name = "权限模式 · 浅色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "权限模式 · 深色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsPermissionsPreview() {
    GlassPreviewHost {
        PermissionsPage(
            settings = AppSettings(permissionMode = PermissionMode.AUTO),
            scrollState = rememberScrollState(),
            backLabel = "返回设置",
            onBack = {},
            onSelect = {},
        )
    }
}

@Preview(
    name = "引擎日志 · 浅色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "引擎日志 · 深色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsEngineLogsPreview() {
    GlassPreviewHost {
        EngineLogsPage(
            logs = listOf(
                "[10:00:00] engine install: verifying rootfs sha256",
                "[10:00:04] engine install: extracting debian rootfs",
                "[10:00:12] cli: installed 2.1.0 (x86_64)",
                "[10:00:12] proot: ready",
            ),
            scrollState = rememberScrollState(),
            backLabel = "返回设置",
            onBack = {},
            onClearLogs = {},
        )
    }
}

@Preview(
    name = "环境变量 · 浅色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "环境变量 · 深色",
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsEnvPreview() {
    GlassPreviewHost {
        EnvPage(
            settings = AppSettings(
                extraEnv = "ANTHROPIC_CUSTOM_HEADERS=X-Foo: bar\nHTTPS_PROXY=http://127.0.0.1:7890",
            ),
            scrollState = rememberScrollState(),
            backLabel = "返回设置",
            onBack = {},
            onEdit = {},
        )
    }
}
