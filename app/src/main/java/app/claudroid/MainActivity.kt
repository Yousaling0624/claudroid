package app.claudroid

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.claudroid.data.AppSettings
import app.claudroid.ui.chat.ChatScreen
import app.claudroid.ui.components.AppDrawer
import app.claudroid.ui.components.pageTransition
import app.claudroid.ui.components.rememberGlassState
import app.claudroid.ui.components.rememberPaneBackdrop
import app.claudroid.ui.glass.LocalPaneBackdrop
import app.claudroid.ui.glass.LocalRootGlassBackdrop
import app.claudroid.ui.glass.claudroidBackground
import app.claudroid.ui.home.HomeScreen
import app.claudroid.ui.settings.SettingsDestination
import app.claudroid.ui.settings.SettingsScreen
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.LocalReduceMotion
import app.claudroid.ui.workspace.WorkspaceScreen
import kotlinx.coroutines.launch

/**
 * The Compose host. Flutter is no longer the frontend: the Activity talks to
 * [AppContainer] directly, so a turn keeps running while the user navigates and no
 * platform channel sits between the UI and the controllers.
 */
class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* best effort */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        askForNotificationPermission()
        val container = (application as ClaudroidApp).container
        // Only a user launch reaches this activity, so syncing here re-registers an
        // auto-backup job cancelled by force-stop without touching a job the system
        // is starting for its own JobService (docs/BACKUP.md §5.5).
        container.backupScheduler.sync(container.backup.savedConfig())
        setContent {
            val settings by container.settings.flow.collectAsState(initial = AppSettings())
            // A low-RAM device keeps the silhouette but skips per-frame RenderEffect
            // work; the solid fallback is the designed degradation, not an error path.
            val lowRam = remember {
                val manager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                manager?.isLowRamDevice == true
            }
            // Blur is a live preference: the flow-backed state recomposes the theme,
            // and every glass pane reads the level from composition. Level 0 is the
            // same solid fallback as "glass disabled", so "关" is visible instead of
            // silently leaving a fixed-strength blur in place.
            ClaudroidTheme(
                themeMode = settings.themeMode,
                glassEnabled = settings.glassEffect && settings.blurLevel > 0 && !lowRam,
                glassBlurLevel = settings.blurLevel,
                hapticsEnabled = settings.hapticsEnabled,
                uiDensity = settings.uiDensity,
            ) {
                AppRoot(container)
            }
        }
    }

    /** Only needed so the "turn still running" notification can appear on Android 13+. */
    private fun askForNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
private fun AppRoot(container: AppContainer) {
    // Four destinations do not justify a navigation dependency; a saved route stack does
    // the job and makes back behave like the user expects (workspace → chat → home).
    var stack by rememberSaveable(
        stateSaver = listSaver(
            save = { it },
            restore = { it },
        )
    ) { mutableStateOf(listOf("home")) }
    val route = stack.last()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    // The app's single captured page layer. Screens receive it through
    // LocalRootGlassBackdrop and mount it only on their content node; the floating
    // chrome samples that node instead of sitting inside its own source.
    val pageGlass = rememberGlassState()
    // The drawer sheet covers the whole window, but a page layer only covers its
    // content node: ChatScreen's source stops above the composer. The sheet's thin
    // tint (Panel is 0.11 in dark) then let the sharp composer read through at the
    // bottom, so the footer capsules sat on the live input bar — two UIs in one band.
    // The pane backdrop puts an opaque canvas base under the captured page.
    val drawerGlass = rememberPaneBackdrop(pageGlass)
    val reduceMotion = LocalReduceMotion.current

    // Hand-off for "send from the landing page": create the session here, then let
    // ChatScreen send after its controller has loaded. The prompt is cleared the moment
    // it is consumed so a configuration change cannot replay it.
    var pendingSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPrompt by rememberSaveable { mutableStateOf<String?>(null) }
    // Bumped by every "new chat" action so HomeScreen drops its draft even though the
    // route string does not change.
    var homeEpoch by rememberSaveable { mutableIntStateOf(0) }
    // Which page a fresh settings screen opens on. Normal entries clear it; the host
    // picker's "管理主机" deep-links straight to the remote-host list.
    var settingsDestination by rememberSaveable { mutableStateOf<String?>(null) }

    fun push(next: String) {
        if (stack.last() != next) stack = stack + next
    }

    fun openSettings(destination: SettingsDestination? = null) {
        settingsDestination = destination?.name
        if (route != "settings") stack = stack + "settings"
        scope.launch { drawerState.close() }
    }

    fun pop() {
        if (stack.size > 1) stack = stack.dropLast(1)
    }

    fun openChat(sessionId: String) {
        // Opening a conversation always resets to home beneath it: switching chats from
        // settings/workspace should not leave those screens behind the back button.
        pendingSessionId = null
        pendingPrompt = null
        stack = listOf("home", "chat:$sessionId")
        scope.launch { drawerState.close() }
    }

    fun startNewChat() {
        pendingSessionId = null
        pendingPrompt = null
        homeEpoch += 1
        stack = listOf("home")
        scope.launch { drawerState.close() }
    }

    fun sendFromHome(text: String, hostId: String?, remoteCwd: String?) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        // Sessions created from the landing page stay drafts until the first turn; the
        // draft carries the chosen host and directory so ChatController routes correctly.
        val session = container.sessions.newSession(
            model = null,
            hostId = hostId,
            remoteCwd = remoteCwd,
        )
        pendingSessionId = session.id
        pendingPrompt = trimmed
        stack = listOf("home", "chat:${session.id}")
    }

    // Use the target value, not the settled value: back pressed while the drawer is
    // still animating in must close it instead of popping the page underneath.
    val drawerOpening = drawerState.targetValue == DrawerValue.Open
    BackHandler(enabled = stack.size > 1 && !drawerOpening) { pop() }
    // ModalNavigationDrawer normally consumes back itself, but our route handler is
    // registered in the same activity; make the drawer's priority explicit so back
    // closes the sheet first instead of popping the page behind it.
    BackHandler(enabled = drawerOpening) { scope.launch { drawerState.close() } }

    CompositionLocalProvider(LocalRootGlassBackdrop provides pageGlass) {
        Box(Modifier.fillMaxSize().claudroidBackground()) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = route != "settings",
                // The drawer face is nearly opaque; the scrim keeps the page behind
                // from reading as a second live layer while the sheet is open.
                scrimColor = ClaudroidTheme.colors.shadow.copy(alpha = 0.30f),
                drawerContent = {
                    // The sheet samples a pane backdrop (canvas + page) instead of just
                    // the page layer, so its blur stays opaque over the composer and
                    // host bar, which the page layer does not cover.
                    CompositionLocalProvider(LocalPaneBackdrop provides drawerGlass) {
                        AppDrawer(
                            container = container,
                            // Keep the active conversation highlighted while settings/workspace
                            // is pushed on top of it; otherwise the drawer selection fades out
                            // during the close animation and reads as a stray press feedback.
                            currentSessionId = stack.asReversed()
                                .firstOrNull { it.startsWith("chat:") }
                                ?.removePrefix("chat:"),
                            // The sheet keeps its content composed while closed; pass the
                            // target so a footer picker cannot survive into the next open.
                            drawerOpen = drawerState.targetValue == DrawerValue.Open,
                            onOpenSession = { id -> openChat(id) },
                            onNewChat = { startNewChat() },
                            onSettings = { openSettings() },
                            onWorkspace = {
                                if (route != "workspace") stack = stack + "workspace"
                                scope.launch { drawerState.close() }
                            },
                            onManageHosts = { openSettings(SettingsDestination.HOSTS) },
                            onClose = { scope.launch { drawerState.close() } },
                            onDeletedCurrent = { startNewChat() },
                            onSelectHost = { id ->
                                scope.launch { container.remote.setDefault(id) }
                            },
                        )
                    }
                },
            ) {
                AnimatedContent(
                    targetState = route,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        fun level(value: String) = if (value == "home") 0 else 1
                        val forward = targetState != "home" && level(targetState) >= level(initialState)
                        pageTransition(forward = forward, reduceMotion = reduceMotion)
                    },
                    label = "route",
                ) { current ->
                    when {
                        current == "settings" -> SettingsScreen(
                            container = container,
                            onBack = { pop() },
                            onOpenWorkspace = { push("workspace") },
                            initialDestination = settingsDestination?.let {
                                SettingsDestination.fromKey(it)
                            },
                            onOpenSession = { id -> openChat(id) },
                        )
                        current == "workspace" -> WorkspaceScreen(
                            container = container,
                            onBack = { pop() },
                        )
                        current.startsWith("chat:") -> {
                            val sessionId = current.removePrefix("chat:")
                            ChatScreen(
                                container = container,
                                sessionId = sessionId,
                                initialPrompt = pendingPrompt.takeIf { pendingSessionId == sessionId },
                                onInitialPromptConsumed = {
                                    pendingSessionId = null
                                    pendingPrompt = null
                                },
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onNewChat = { startNewChat() },
                                onOpenWorkspace = { push("workspace") },
                                onOpenSettings = { openSettings() },
                            )
                        }
                        else -> HomeScreen(
                            container = container,
                            resetKey = homeEpoch,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onNewChat = { startNewChat() },
                            onOpenSettings = { openSettings() },
                            onOpenWorkspace = { push("workspace") },
                            onManageHosts = { openSettings(SettingsDestination.HOSTS) },
                            onOpenSession = { id -> openChat(id) },
                            onSend = ::sendFromHome,
                        )
                    }
                }
            }
        }
    }
}
