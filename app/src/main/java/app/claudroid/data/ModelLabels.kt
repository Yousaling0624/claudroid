package app.claudroid.data

import app.claudroid.data.AppSettings
import app.claudroid.data.ModelTier
import app.claudroid.remote.RemoteHostsState
import app.claudroid.remote.RemotePhase

/**
 * Text shown on the composer chip. A selected tier leads with its label so the user
 * sees "Opus" rather than the provider's concrete model id; the mapped model is kept
 * as a short suffix because gateways can remap the same tier per install.
 *
 * "CLI 默认" means the app deliberately passes no `--model` at all, which is different
 * from a raw model field: a raw field is forwarded verbatim, including Magpie-style
 * route-group ids such as `auto/dfmodel[1m]`.
 */
fun composerModelLabel(settings: AppSettings): String {
    if (settings.usesAutoModel) return "CLI 默认"
    val tier = settings.resolvedActiveTier ?: return settings.model.ifBlank { "默认" }
    val mapped = settings.tierModel(tier)
    return if (mapped.isEmpty()) tier.label else "${tier.label} · $mapped"
}

/**
 * Assistant signature / chat top-bar line. Running status is handled separately by
 * ChatStatus; this is the idle label.
 */
fun chatModelLabel(settings: AppSettings): String {
    if (settings.usesAutoModel) return "CLI 默认 · 不指定模型"
    val tier = settings.resolvedActiveTier
        ?: return settings.model.ifBlank { "CLI 默认 · 不指定模型" }
    val mapped = settings.tierModel(tier).ifEmpty { "官方默认" }
    return "${tier.label} · $mapped"
}

/** Concrete mapping row: the configured model, or the official-default fallback. */
fun tierMappingLabel(settings: AppSettings, tier: ModelTier): String =
    settings.tierModel(tier).ifEmpty { "官方默认" }

/**
 * Compact label for the floating model pill. The pill has room for one short
 * word, so a selected tier shows its name only; the full mapping stays in the
 * picker and in the assistant signature.
 *
 * Raw ids use their last path segment ("nvidia/nemotron-…" → "nemotron-…"):
 * the vendor prefix repeats what the provider row already says, while the
 * segment is what tells one model from another. Long names keep their start,
 * which is the family name people recognize; the full label is in the tooltip
 * and the settings page.
 */
fun shortModelLabel(settings: AppSettings): String {
    if (settings.usesAutoModel) return "CLI 默认"
    settings.resolvedActiveTier?.let { return it.label }
    val raw = settings.model.trim().ifBlank { "默认" }
    val name = raw.substringAfterLast('/').ifEmpty { raw }
    return if (name.length > 13) name.take(12) + "…" else name
}

/** One-line summary for the tier chip row's supporting copy. */
fun activeTierSummary(settings: AppSettings): String {
    if (settings.usesAutoModel) return "CLI 默认 · 不指定模型"
    val tier = settings.resolvedActiveTier
        ?: return "默认 / 路由组 · ${settings.model.ifBlank { "未设置" }}"
    return "${tier.label} · ${tierMappingLabel(settings, tier)}"
}

/**
 * Model name for the active execution target.
 *
 * A remote session must never fall back to the phone's `AppSettings.model`: the host
 * owns its Claude login and model config, so showing a local id is factually wrong
 * (and was the reported bug). The host's live `/health` wins, then the last value
 * persisted with the host profile; only when neither exists do we say "加载中…" or
 * "未获取". `hasRemoteModel` lets the screen decide whether a health refresh is
 * still needed without duplicating that precedence.
 */
fun remoteModelLabel(hostId: String, state: RemoteHostsState): String {
    knownRemoteModel(hostId, state)?.let { return it }
    return when (state.runtime[hostId]?.phase) {
        null, RemotePhase.CONNECTING -> "加载中…"
        RemotePhase.ONLINE, RemotePhase.ERROR, RemotePhase.OFFLINE -> "未获取"
    }
}

/** True when the host has a usable model id, live or from its last health snapshot. */
fun hasRemoteModel(hostId: String, state: RemoteHostsState): Boolean =
    knownRemoteModel(hostId, state) != null

private fun knownRemoteModel(hostId: String, state: RemoteHostsState): String? {
    val live = state.runtime[hostId]?.health?.defaultModel?.trim().orEmpty()
    if (live.isNotEmpty()) return live
    return state.hosts.firstOrNull { it.id == hostId }
        ?.defaultModel
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}
