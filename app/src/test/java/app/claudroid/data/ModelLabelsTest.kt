package app.claudroid.data

import app.claudroid.data.AppSettings
import app.claudroid.data.ModelTier
import app.claudroid.remote.RemoteHealth
import app.claudroid.remote.RemoteHostProfile
import app.claudroid.remote.RemoteHostsState
import app.claudroid.remote.RemotePhase
import app.claudroid.remote.RemoteRuntime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelLabelsTest {

    private val base = AppSettings(model = "auto/hy4free")

    @Test
    fun composerShowsModelWithoutActiveTier() {
        assertEquals("auto/hy4free", composerModelLabel(base))
    }

    @Test
    fun composerShowsTierAndMappedModel() {
        val settings = base.copy(activeTier = ModelTier.OPUS.name, opusModel = "auto/hy4free")
        assertEquals("Opus · auto/hy4free", composerModelLabel(settings))
    }

    @Test
    fun unmappedTierHasShortComposerLabel() {
        val settings = base.copy(activeTier = ModelTier.SONNET.name)
        assertEquals("Sonnet", composerModelLabel(settings))
    }

    @Test
    fun chatLabelFallsBackToOfficialDefault() {
        val settings = base.copy(activeTier = ModelTier.FABLE.name)
        assertEquals("Fable · 官方默认", chatModelLabel(settings))
    }

    @Test
    fun chatLabelShowsTierMapping() {
        val settings = base.copy(activeTier = ModelTier.HAIKU.name, haikuModel = "small-model")
        assertEquals("Haiku · small-model", chatModelLabel(settings))
    }

    @Test
    fun tierMappingLabelUsesConfiguredValue() {
        val settings = base.copy(sonnetModel = "claude-sonnet-5-5")
        assertEquals("claude-sonnet-5-5", tierMappingLabel(settings, ModelTier.SONNET))
        assertEquals("官方默认", tierMappingLabel(settings, ModelTier.OPUS))
    }

    @Test
    fun activeTierSummaryExplainsDefaultRouteGroup() {
        assertEquals("默认 / 路由组 · auto/hy4free", activeTierSummary(base))
    }

    @Test
    fun activeTierSummaryExplainsSelectedTier() {
        val settings = base.copy(activeTier = ModelTier.OPUS.name, opusModel = "auto/hy4free")
        assertEquals("Opus · auto/hy4free", activeTierSummary(settings))
    }

    @Test
    fun autoMeansNoModelFlagRatherThanARawModelId() {
        val auto = base.copy(activeTier = AppSettings.AUTO_MODEL)
        assertEquals("CLI 默认", composerModelLabel(auto))
        assertEquals("CLI 默认 · 不指定模型", chatModelLabel(auto))
        assertEquals("CLI 默认 · 不指定模型", activeTierSummary(auto))
    }

    @Test
    fun emptyModelFieldIsReportedAsCliDefault() {
        val empty = AppSettings(model = "")
        assertEquals("默认", composerModelLabel(empty))
        assertEquals("CLI 默认 · 不指定模型", chatModelLabel(empty))
    }

    @Test
    fun shortLabelKeepsOnlyTheTierName() {
        val settings = base.copy(activeTier = ModelTier.OPUS.name, opusModel = "auto/hy4free")
        assertEquals("Opus", shortModelLabel(settings))
    }

    @Test
    fun shortLabelFallsBackToTheRawModel() {
        assertEquals("hy4free", shortModelLabel(base))
        assertEquals("CLI 默认", shortModelLabel(base.copy(activeTier = AppSettings.AUTO_MODEL)))
        assertEquals("默认", shortModelLabel(AppSettings(model = "")))
    }

    @Test
    fun shortLabelUsesTheLastPathSegment() {
        val nested = AppSettings(model = "nvidia/nvidia/nemotron-3.5-lightning-30b-a3b")
        assertEquals("nemotron-3.5…", shortModelLabel(nested))
    }

    @Test
    fun shortLabelTruncatesVeryLongModelIds() {
        val long = AppSettings(model = "vendor/some-very-long-routing-group")
        assertEquals("some-very-lo…", shortModelLabel(long))
    }

    private fun host(defaultModel: String? = null) = RemoteHostProfile(
        id = "h1",
        name = "Mac mini",
        baseUrl = "https://host.example",
        tokenSealed = "sealed",
        defaultModel = defaultModel,
    )

    private fun state(
        profile: RemoteHostProfile = host(),
        phase: RemotePhase? = null,
        liveModel: String? = null,
    ) = RemoteHostsState(
        hosts = listOf(profile),
        defaultHostId = profile.id,
        runtime = if (phase == null) {
            emptyMap()
        } else {
            mapOf(
                profile.id to RemoteRuntime(
                    phase = phase,
                    health = liveModel?.let { RemoteHealth(defaultModel = it) },
                ),
            )
        },
    )

    @Test
    fun remoteLabelPrefersLiveHealthOverThePersistedSnapshot() {
        val s = state(host(defaultModel = "stale-model"), RemotePhase.ONLINE, liveModel = "claude-opus-5")
        assertEquals("claude-opus-5", remoteModelLabel("h1", s))
        assertTrue(hasRemoteModel("h1", s))
    }

    @Test
    fun remoteLabelFallsBackToThePersistedHostModel() {
        // App restarted / host offline: no runtime entry, but hosts.json kept the last
        // reported model, which is still the truth about that host's config.
        assertEquals("host-model", remoteModelLabel("h1", state(host(defaultModel = "host-model"))))
        assertTrue(hasRemoteModel("h1", state(host(defaultModel = "host-model"))))
    }

    @Test
    fun remoteLabelShowsLoadingWhileTheProbeIsInFlight() {
        assertEquals("加载中…", remoteModelLabel("h1", state(phase = RemotePhase.CONNECTING)))
        assertFalse(hasRemoteModel("h1", state(phase = RemotePhase.CONNECTING)))
    }

    @Test
    fun remoteLabelNeverFallsBackToALocalModelName() {
        // Settled without a model: the screen must say "未获取", not invent one.
        for (phase in listOf(RemotePhase.ONLINE, RemotePhase.ERROR, RemotePhase.OFFLINE)) {
            val s = state(phase = phase, liveModel = "   ")
            assertEquals("未获取", remoteModelLabel("h1", s))
            assertFalse(hasRemoteModel("h1", s))
        }
    }

    @Test
    fun blankPersistedModelCountsAsUnavailable() {
        val s = state(host(defaultModel = "  "))
        assertEquals("加载中…", remoteModelLabel("h1", s))
        assertFalse(hasRemoteModel("h1", s))
    }
}
