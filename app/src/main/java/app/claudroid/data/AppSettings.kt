package app.claudroid.data

import kotlinx.serialization.Serializable

/** How the API key is presented to the endpoint. Gateways differ (see README). */
enum class AuthStyle(val label: String) {
    BEARER("Authorization: Bearer"),
    API_KEY("x-api-key"),
    BOTH("两个都发"),
}

/** Which wire protocol the configured endpoint speaks. */
enum class ApiFlavor(val label: String, val hint: String) {
    ANTHROPIC("Anthropic 兼容", "直接把 Anthropic Messages 协议发给网关"),
    OPENAI("OpenAI 兼容", "App 内置本地代理，转译成 /v1/chat/completions"),
}

enum class PermissionMode(val cli: String, val label: String, val hint: String) {
    AUTO(
        "auto",
        "自动",
        "官方 Auto 模式：CLI 内置分类器审查敏感操作，网关 / 本机代理也可用；分类器模型可在「功能与实验」指定。",
    ),
    BYPASS("bypassPermissions", "完全放行", "不询问，所有工具直接执行。root 场景常用。"),
    ACCEPT_EDITS("acceptEdits", "自动改文件", "文件编辑和常见文件命令自动通过，其他命令仍会被拒绝。"),
    MANUAL("default", "默认（只读）", "无交互宿主：需要批准的工具调用会被直接拒绝，并告知模型。"),
    PLAN("plan", "只读规划", "只做计划，不落地修改。"),
}

/** Official `--effort` levels. [cli] is blank for "let Claude Code decide". */
enum class EffortLevel(val cli: String, val label: String, val hint: String) {
    AUTO("", "自动", "沿用官方默认 effort"),
    LOW("low", "低", "更快、更省"),
    MEDIUM("medium", "中", "平衡"),
    HIGH("high", "高", "更深入的推理"),
    XHIGH("xhigh", "很高", "长任务与复杂调试"),
    MAX("max", "最高", "最难的任务，耗时与消耗最高"),
}

/** How the embedded CLI is launched. */
enum class EngineMode(val label: String, val hint: String) {
    AUTO("自动", "有 root 授权时用 chroot，否则用 PRoot（免 root）"),
    PROOT("Proot", "始终使用 PRoot，不需要 root；能力受 Android 沙箱限制"),
    ROOT("Root", "始终使用 root + chroot；未授权时任务无法运行"),
}

/** List density: how much air rows keep and how large their text is. */
enum class UiDensity(val label: String, val hint: String) {
    STANDARD("标准", "常规行距与字号，阅读更舒展"),
    COMPACT("紧凑", "更紧的行距和略小字号，同屏显示更多内容"),
}

@Serializable
data class AppSettings(
    val apiFlavor: ApiFlavor = ApiFlavor.ANTHROPIC,
    val baseUrl: String = "https://api.anthropic.com",
    val apiKey: String = "",
    // Anthropic's public API authenticates with x-api-key; most gateways want Bearer.
    val authStyle: AuthStyle = AuthStyle.API_KEY,
    val model: String = "claude-sonnet-5-5",
    val smallModel: String = "",
    /**
     * Which Claude Code tier the next turn should request. Empty keeps the legacy
     * behavior: [model] is passed to `--model` as-is. A non-empty value is an
     * [ModelTier.name] and is passed as a CLI alias so per-tier mappings apply.
     */
    val activeTier: String = "",
    /** Concrete backend model for each tier; blank means "official/CLI default". */
    val opusModel: String = "",
    val fableModel: String = "",
    val sonnetModel: String = "",
    val haikuModel: String = "",
    val permissionMode: PermissionMode = PermissionMode.BYPASS,
    val engineMode: EngineMode = EngineMode.AUTO,
    /** Claude 工作目录：相对当前工作区的子目录，空串表示工作区根目录（guest /work）。 */
    val claudeWorkDir: String = "",
    val autoUpdate: Boolean = true,
    val maxTurns: Int = 0,
    /**
     * Gzip-compress local sessions untouched for this many days. 0 disables the
     * sweep; compression is lossless and skips remote-bound sessions.
     */
    val sessionCompressDays: Int = 30,
    val themeMode: Int = 0, // 0 system, 1 light, 2 dark
    /** List density for the transcript and the session drawer. */
    val uiDensity: UiDensity = UiDensity.STANDARD,
    /**
     * 玻璃背景的模糊强度：0 关、1 低、2 中、3 高。全局一个值，所有页面共用；
     * 0 同时关闭玻璃材质（降级为半透明实色 + 1dp 描边）。
     */
    val blurLevel: Int = 2,
    /**
     * Whether floating chrome uses the sampled liquid-glass material. Off (or a
     * low-RAM device) keeps the same silhouette but paints an opaque-ish solid, which
     * is cheaper and always readable. Independent of [blurLevel] so the material can
     * be disabled without losing the user's blur preference.
     */
    val glassEffect: Boolean = true,
    /** Light tap feedback on every custom control. OEM system haptics still win. */
    val hapticsEnabled: Boolean = true,
    val extraSystemPrompt: String = "",
    val extraEnv: String = "",
    /**
     * HTTP proxy exported to the CLI and the workspace terminal. Blank follows Android's
     * current system HTTP proxy; an explicit value must be `http://` or `https://`
     * because Claude Code does not support SOCKS. It may contain proxy credentials, so
     * it is never logged and never included in a backup.
     */
    val networkProxy: String = "",
    /** Experimental Claude Code features, surfaced as switches in 设置 → 功能与实验. */
    val agentTeams: Boolean = false,
    val workflows: Boolean = true,
    val autoMemory: Boolean = true,
    val backgroundTasks: Boolean = true,
    val extendedThinking: Boolean = true,
    val effort: EffortLevel = EffortLevel.AUTO,
    /** Optional model for subagents/teammates; blank inherits the lead model. */
    val subagentModel: String = "",
    /** Optional classifier model for official Auto permission mode. */
    val autoModeModel: String = "",
) {
    /**
     * Local gateways (Ollama, LM Studio, llama.cpp) usually have no key. Requiring one
     * would make the app unusable with the most common offline setup.
     */
    val isConfigured: Boolean
        get() = apiKey.isNotBlank() || isLocalEndpoint()

    fun isLocalEndpoint(): Boolean {
        val host = runCatching { java.net.URI(normalizedBaseUrl()).host }.getOrNull()?.lowercase()
            ?: return false
        if (host == "localhost" || host == "::1" || host == "[::1]" || host == "10.0.2.2") return true
        if (host.endsWith(".local") || host.endsWith(".lan")) return true
        val octets = host.split('.').mapNotNull { it.toIntOrNull() }
        if (octets.size != 4) return false
        return when {
            octets[0] == 10 -> true
            octets[0] == 127 -> true
            octets[0] == 192 && octets[1] == 168 -> true
            octets[0] == 172 && octets[1] in 16..31 -> true
            else -> false
        }
    }

    /**
     * The Anthropic SDK appends `/v1/messages` to ANTHROPIC_BASE_URL, so a base URL that
     * already ends in /v1 produces /v1/v1/messages and a 404. Strip the endpoint path
     * instead of letting the user discover that the hard way.
     */
    fun normalizedBaseUrl(): String {
        var url = baseUrl.trim().trimEnd('/')
        if (url.endsWith("/v1/messages")) url = url.removeSuffix("/v1/messages")
        else if (url.endsWith("/messages")) url = url.removeSuffix("/messages")
        if (url.endsWith("/v1")) url = url.removeSuffix("/v1")
        return url.ifBlank { "https://api.anthropic.com" }
    }

    /**
     * "Auto" is an app-level choice, not a CLI alias: Claude Code has no `--model auto`.
     * It means "omit --model and let the CLI resolve its official default".
     */
    val usesAutoModel: Boolean
        get() = activeTier.trim().equals(AUTO_MODEL, ignoreCase = true)

    /** Null means "no tier selected"; callers should fall back to [model]. */
    val resolvedActiveTier: ModelTier?
        get() = if (usesAutoModel) null else ModelTier.fromStored(activeTier)

    fun tierModel(tier: ModelTier): String = when (tier) {
        ModelTier.OPUS -> opusModel
        ModelTier.FABLE -> fableModel
        ModelTier.SONNET -> sonnetModel
        ModelTier.HAIKU -> haikuModel
    }.trim()

    /** Keeps the per-tier mapping update in one place for the settings UI. */
    fun withTierModel(tier: ModelTier, value: String): AppSettings {
        val clean = value.trim()
        return when (tier) {
            ModelTier.OPUS -> copy(opusModel = clean)
            ModelTier.FABLE -> copy(fableModel = clean)
            ModelTier.SONNET -> copy(sonnetModel = clean)
            ModelTier.HAIKU -> copy(haikuModel = clean)
        }
    }

    /**
     * A concrete model for gateways that cannot understand tier aliases. An unmapped
     * tier falls back to [model], which is also what existing installs already use.
     */
    fun modelForTier(tier: ModelTier): String = tierModel(tier).ifBlank { model.trim() }

    /**
     * True when [candidate] is a concrete model the user explicitly configured and that
     * the OpenAI-compatible proxy must forward verbatim. Tier mappings are here because
     * the CLI may resolve an alias against `ANTHROPIC_DEFAULT_*_MODEL` before the request
     * reaches the proxy. Subagent and Auto-mode classifier models are equally explicit
     * choices: without this the proxy would rewrite them to the global default and the
     * subagent / classifier would never receive the model the user selected.
     */
    fun isConfiguredTierModel(candidate: String): Boolean {
        val value = candidate.trim()
        if (value.isEmpty()) return false
        return ModelTier.entries.any { tierModel(it).equals(value, ignoreCase = true) } ||
            listOf(subagentModel, autoModeModel).any { it.trim().equals(value, ignoreCase = true) }
    }

    /**
     * What `--model` receives. A tier alias keeps the CLI's own prompt/model routing
     * intact and is what makes the per-tier env mappings take effect. Auto omits the
     * flag entirely so the CLI can use its runtime/account default.
     */
    fun effectiveModelArg(): String =
        if (usesAutoModel) "" else resolvedActiveTier?.alias ?: model.trim()

    /**
     * Env overrides understood by Claude Code. Empty tiers are omitted so the CLI's
     * built-in defaults still apply; user-supplied `extraEnv` is merged later and wins.
     *
     * Haiku doubles as the small/fast model unless an explicit small model is set, the
     * same fallback Magpie uses for `ANTHROPIC_SMALL_FAST_MODEL`.
     */
    fun modelEnv(): Map<String, String> = buildMap {
        tierModel(ModelTier.OPUS).takeIf { it.isNotBlank() }
            ?.let { put("ANTHROPIC_DEFAULT_OPUS_MODEL", it) }
        tierModel(ModelTier.FABLE).takeIf { it.isNotBlank() }
            ?.let { put("ANTHROPIC_DEFAULT_FABLE_MODEL", it) }
        tierModel(ModelTier.SONNET).takeIf { it.isNotBlank() }
            ?.let { put("ANTHROPIC_DEFAULT_SONNET_MODEL", it) }
        tierModel(ModelTier.HAIKU).takeIf { it.isNotBlank() }
            ?.let { put("ANTHROPIC_DEFAULT_HAIKU_MODEL", it) }
        val small = smallModel.trim().ifBlank { tierModel(ModelTier.HAIKU) }
        if (small.isNotBlank()) put("ANTHROPIC_SMALL_FAST_MODEL", small)
    }

    companion object {
        /** Stored in [activeTier] for the app-level "Auto" model choice. */
        const val AUTO_MODEL = "AUTO"
    }
}

/**
 * Resolves the persisted blur preference across the 4-level migration.
 *
 * Older installs stored 0=轻 / 1=中 / 2=强 under `blur_level`, with no "off" state.
 * The new key `blur_level_v2` stores 0=关 / 1=低 / 2=中 / 3=高. Mapping the old
 * values by index would silently turn an old "轻" into "关", so legal legacy values
 * shift up by one; a missing value keeps the default (中). The new key always wins.
 */
fun resolveBlurLevel(newValue: Int?, legacyValue: Int?): Int =
    newValue?.coerceIn(0, 3)
        ?: legacyValue?.let { (it + 1).coerceIn(1, 3) }
        ?: 2

/** One-tap provider setup. Keeps the existing API key when applied. */
data class ProviderPreset(
    val id: String,
    val label: String,
    val flavor: ApiFlavor,
    val baseUrl: String,
    val authStyle: AuthStyle,
    val model: String,
    val hint: String,
)

object Providers {
    val all = listOf(
        ProviderPreset(
            id = "anthropic",
            label = "Anthropic 官方",
            flavor = ApiFlavor.ANTHROPIC,
            baseUrl = "https://api.anthropic.com",
            authStyle = AuthStyle.API_KEY,
            model = "claude-sonnet-5-5",
            hint = "官方 Messages API，需要 x-api-key；可在模型档位里映射 Opus/Fable/Sonnet/Haiku",
        ),
        ProviderPreset(
            id = "openrouter",
            label = "OpenRouter",
            flavor = ApiFlavor.OPENAI,
            baseUrl = "https://openrouter.ai/api/v1",
            authStyle = AuthStyle.BEARER,
            model = "anthropic/claude-sonnet-4.5",
            hint = "一个 key 用多家模型；可在设置里拉取模型列表",
        ),
        ProviderPreset(
            id = "ollama",
            label = "本地 Ollama",
            flavor = ApiFlavor.OPENAI,
            baseUrl = "http://127.0.0.1:11434/v1",
            authStyle = AuthStyle.BEARER,
            model = "qwen2.5-coder:7b",
            hint = "手机本机或局域网模型，无需 API Key",
        ),
    )

    fun apply(settings: AppSettings, preset: ProviderPreset): AppSettings = settings.copy(
        apiFlavor = preset.flavor,
        baseUrl = preset.baseUrl,
        authStyle = preset.authStyle,
        model = preset.model,
        // Mappings name concrete models on the old backend. Carrying them over would
        // silently override the preset model (and often point at ids that do not exist).
        activeTier = "",
        smallModel = "",
        opusModel = "",
        fableModel = "",
        sonnetModel = "",
        haikuModel = "",
    )
}

/**
 * A preset is active only when both the protocol and the normalized base URL match.
 * Anything else is a hand-edited endpoint, which the UI labels 自定义.
 */
fun activeProviderPreset(settings: AppSettings): ProviderPreset? =
    Providers.all.firstOrNull {
        settings.apiFlavor == it.flavor &&
            settings.baseUrl.trimEnd('/') == it.baseUrl.trimEnd('/')
    }
