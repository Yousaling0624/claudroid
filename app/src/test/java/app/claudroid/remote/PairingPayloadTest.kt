package app.claudroid.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingPayloadTest {

    private val httpsUrl = "https%3A%2F%2Fclaude.example.com"
    private val lanUrl = "http%3A%2F%2F192.168.1.5%3A8787"

    @Test
    fun `parses the daemon QR payload`() {
        val payload = requireNotNull(
            PairingPayload.tryParse(
                "  claudroid://pair?v=1&url=$httpsUrl&code=abcd2345&name=dev%20box  ",
            ),
        )
        assertEquals("https://claude.example.com", payload.baseUrl)
        assertEquals("ABCD2345", payload.code)
        assertEquals("dev box", payload.name)
    }

    @Test
    fun `accepts a missing version and an absent name`() {
        val payload = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?url=$lanUrl&code=abcd2345"),
        )
        assertEquals("http://192.168.1.5:8787", payload.baseUrl)
        assertEquals("ABCD2345", payload.code)
        assertEquals("", payload.name)
    }

    @Test
    fun `decodes plus and percent-encoded UTF-8 in the name`() {
        val plus = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=$lanUrl&code=ABCD2345&name=dev+box"),
        )
        assertEquals("dev box", plus.name)

        val utf8 = requireNotNull(
            PairingPayload.tryParse(
                "claudroid://pair?v=1&url=$lanUrl&code=ABCD2345&name=%E5%BC%80%E5%8F%91%E6%9C%BA",
            ),
        )
        assertEquals("开发机", utf8.name)
    }

    @Test
    fun `strips every trailing slash from the base URL`() {
        val multiple = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=$httpsUrl%2F%2F%2F&code=ABCD2345"),
        )
        assertEquals("https://claude.example.com", multiple.baseUrl)

        val single = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=$lanUrl%2F&code=ABCD2345"),
        )
        assertEquals("http://192.168.1.5:8787", single.baseUrl)

        // Path prefixes are legitimate (reverse proxies mount the daemon there).
        val prefixed = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=https%3A%2F%2Fexample.com%2Fclaude&code=ABCD2345"),
        )
        assertEquals("https://example.com/claude", prefixed.baseUrl)
    }

    @Test
    fun `trims and uppercases the code`() {
        val payload = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=$httpsUrl&code=%20abcd2345%20"),
        )
        assertEquals("ABCD2345", payload.code)
    }

    @Test
    fun `matches scheme and host case-insensitively`() {
        val payload = requireNotNull(
            PairingPayload.tryParse("CLAUDROID://PAIR?v=1&url=$httpsUrl&code=ABCD2345"),
        )
        assertEquals("https://claude.example.com", payload.baseUrl)
    }

    @Test
    fun `rejects foreign schemes hosts and versions`() {
        assertNull(PairingPayload.tryParse("https://pair?v=1&url=$httpsUrl&code=ABCD2345"))
        assertNull(PairingPayload.tryParse("claudroid://other?v=1&url=$httpsUrl&code=ABCD2345"))
        assertNull(
            PairingPayload.tryParse("claudroid://pair.example.com?v=1&url=$httpsUrl&code=ABCD2345"),
        )
        assertNull(
            "a non-numeric port is a malformed URI",
            PairingPayload.tryParse("claudroid://pair:abc?url=$httpsUrl&code=ABCD2345"),
        )
        assertNull(PairingPayload.tryParse("claudroid://pair?v=2&url=$httpsUrl&code=ABCD2345"))
        assertNull(PairingPayload.tryParse("claudroid://pair?v=0&url=$httpsUrl&code=ABCD2345"))
        assertNull(PairingPayload.tryParse("claudroid://pair?v=&url=$httpsUrl&code=ABCD2345"))
    }

    @Test
    fun `rejects malformed codes`() {
        listOf("SHORT", "ABC2345", "ABCD23456", "ABCDEFG1", "ABCDEFG0", "%ZZ").forEach { code ->
            assertNull(
                "code $code must be rejected",
                PairingPayload.tryParse("claudroid://pair?v=1&url=$httpsUrl&code=$code"),
            )
        }
        assertNull(
            "a missing code must be rejected",
            PairingPayload.tryParse("claudroid://pair?v=1&url=$httpsUrl"),
        )
    }

    @Test
    fun `accepts the I and O codes the shared pattern allows`() {
        // claudroid-bridge never generates I/O (its alphabet drops look-alike
        // letters), but `^[A-Z2-9]{8}$` -- identical to pairing.dart -- accepts
        // them; keeping the two frontends in parity beats tightening one.
        val i = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=$httpsUrl&code=IIIIIIII"),
        )
        assertEquals("IIIIIIII", i.code)
        val o = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=$httpsUrl&code=OOOOOOOO"),
        )
        assertEquals("OOOOOOOO", o.code)
    }

    @Test
    fun `rejects base URLs that cannot be a host address`() {
        listOf(
            "",
            "ftp%3A%2F%2Fclaude.example.com",
            "http%3A%2F%2F",
            "http%3A%2F%2F%2Fpath",
            "https%3A%2F%2Fclaude.example.com%3Fx%3D1",
            "https%3A%2F%2Fclaude.example.com%23f",
            "https%3A%2F%2Fclaude.example.com%3F",
            "https%3A%2F%2Fclaude.example.com%23",
            "http%3A%2F%2Fexample.com%2F%ZZ",
        ).forEach { url ->
            assertNull(
                "url '$url' must be rejected",
                PairingPayload.tryParse("claudroid://pair?v=1&url=$url&code=ABCD2345"),
            )
        }
        assertNull(
            "a missing url must be rejected",
            PairingPayload.tryParse("claudroid://pair?v=1&code=ABCD2345"),
        )
    }

    @Test
    fun `caps the suggested name at forty characters`() {
        val over = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=$httpsUrl&code=ABCD2345&name=${"y".repeat(41)}"),
        )
        assertEquals(40, over.name.length)

        val far = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=$httpsUrl&code=ABCD2345&name=${"x".repeat(80)}"),
        )
        assertEquals("x".repeat(40), far.name)
    }

    @Test
    fun `rejects empty and oversized payloads`() {
        assertNull(PairingPayload.tryParse(null))
        assertNull(PairingPayload.tryParse(""))
        assertNull(PairingPayload.tryParse("   "))
        assertNull(PairingPayload.tryParse("not a QR"))
        assertNull(PairingPayload.tryParse("x".repeat(5000)))

        // 4096 code units is still inside the limit; one more is not.
        val base = "claudroid://pair?v=1&url=$httpsUrl&code=ABCD2345&name="
        val atLimit = base + "x".repeat(4096 - base.length)
        assertEquals(4096, atLimit.length)
        assertEquals(40, requireNotNull(PairingPayload.tryParse(atLimit)).name.length)
        assertNull(PairingPayload.tryParse(atLimit + "x"))
    }

    @Test
    fun `salvages a broken escape in the optional name`() {
        // Mirrors flutter/test/pairing_test.dart: a broken escape in the label
        // must not throw away an otherwise valid pairing.
        val payload = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=$lanUrl&code=ABCD2345&name=%ZZ"),
        )
        assertEquals("ABCD2345", payload.code)
        assertEquals("http://192.168.1.5:8787", payload.baseUrl)
        assertEquals("%ZZ", payload.name)
    }

    @Test
    fun `rejects incomplete UTF-8 percent escapes`() {
        assertNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=$lanUrl&code=ABCD2345&name=%E5"),
        )
        assertNull(PairingPayload.tryParse("claudroid://pair?v=1&url=$lanUrl&code=%E5"))
    }

    @Test
    fun `rejects a payload without a query or with a fragment first`() {
        assertNull(PairingPayload.tryParse("claudroid://pair"))
        assertNull(
            PairingPayload.tryParse("claudroid://pair#frag?url=$httpsUrl&code=ABCD2345"),
        )
    }

    @Test
    fun `never exposes the code through toString`() {
        val payload = requireNotNull(
            PairingPayload.tryParse("claudroid://pair?v=1&url=$httpsUrl&code=ABCD2345"),
        )
        assertFalse(payload.toString().contains("ABCD2345"))
        assertTrue(payload.toString().contains("https://claude.example.com"))
    }
}
