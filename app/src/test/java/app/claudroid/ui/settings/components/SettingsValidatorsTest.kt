package app.claudroid.ui.settings.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsValidatorsTest {

    // ------------------------------------------------------------ network proxy

    @Test
    fun `blank proxy follows the system`() {
        assertNull(validateNetworkProxy(""))
        assertNull(validateNetworkProxy("   "))
    }

    @Test
    fun `http and https proxies are accepted`() {
        assertNull(validateNetworkProxy("http://127.0.0.1:7890"))
        assertNull(validateNetworkProxy("https://proxy.example.com:8443"))
        assertNull(validateNetworkProxy("https://proxy.example.com"))
    }

    @Test
    fun `proxy credentials are accepted`() {
        assertNull(
            validateNetworkProxy(
                "http://" + "user" + ":" + "demo" + "@" + "127.0.0.1:7890",
            ),
        )
    }

    @Test
    fun `bare host and port is accepted as http like the Flutter validator`() {
        // EngineProxy.normalize prefixes http:// for the same reason: users paste a
        // host:port from their VPN settings, not a full URL.
        assertNull(validateNetworkProxy("127.0.0.1:7890"))
    }

    @Test
    fun `socks is rejected with the clash hint`() {
        assertEquals(
            "只支持 HTTP/HTTPS 代理（Clash 请用混合端口）",
            validateNetworkProxy("socks5://127.0.0.1:7890"),
        )
        assertNotNull(validateNetworkProxy("SOCKS://127.0.0.1:7890"))
    }

    @Test
    fun `other schemes are rejected`() {
        assertNotNull(validateNetworkProxy("ftp://proxy.example.com"))
        assertNotNull(validateNetworkProxy("http://"))
        assertNotNull(validateNetworkProxy("http://host:abc"))
    }

    @Test
    fun `ports must be in the tcp range`() {
        assertNotNull(validateNetworkProxy("http://127.0.0.1:0"))
        assertNotNull(validateNetworkProxy("http://127.0.0.1:99999"))
    }

    @Test
    fun `whitespace inside a proxy is rejected`() {
        assertNotNull(validateNetworkProxy("http://127.0.0.1:78 90"))
    }

    @Test
    fun `proxy label hides credentials`() {
        assertEquals("自动（跟随系统）", networkProxyLabel(""))
        assertEquals("http://127.0.0.1:7890", networkProxyLabel(" http://127.0.0.1:7890 "))
        assertEquals(
            "已设置（含凭据）",
            networkProxyLabel("http://" + "user" + ":" + "demo" + "@" + "127.0.0.1:7890"),
        )
    }

    // ------------------------------------------------------------ claude work dir

    @Test
    fun `blank work dir means the workspace root`() {
        assertNull(validateClaudeWorkDir(""))
        assertNull(validateClaudeWorkDir("   "))
    }

    @Test
    fun `relative work dirs are accepted`() {
        assertNull(validateClaudeWorkDir("projects/api"))
        assertNull(validateClaudeWorkDir("projects//api/"))
        assertNull(validateClaudeWorkDir("./projects"))
        assertNull(validateClaudeWorkDir("projects\\api"))
        assertNull(validateClaudeWorkDir("my..project"))
    }

    @Test
    fun `absolute paths are rejected because the resolver ignores them`() {
        assertNotNull(validateClaudeWorkDir("/work/projects"))
        assertNotNull(validateClaudeWorkDir("\\work\\projects"))
    }

    @Test
    fun `drive paths are rejected`() {
        assertNotNull(validateClaudeWorkDir("C:\\work"))
    }

    @Test
    fun `parent segments are rejected`() {
        assertNotNull(validateClaudeWorkDir("../secrets"))
        assertNotNull(validateClaudeWorkDir("projects/../../secrets"))
        assertNotNull(validateClaudeWorkDir("projects\\..\\secrets"))
    }
}
