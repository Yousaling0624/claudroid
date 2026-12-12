package app.claudroid.remote

import java.io.ByteArrayOutputStream
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Locale

/**
 * QR pairing payload printed by `claudroid-bridge start`
 * (`docs/REMOTE_HOST.md` §3 and `docs/BRIDGE_CONTRACT.md` §6.9).
 *
 * The daemon prints `claudroid://pair?v=1&url=…&code=…&name=…`; the code is the
 * same one-time secret as the text shown in the terminal. This is the Kotlin
 * port of `flutter/lib/models/pairing.dart`: a malformed or foreign QR must be
 * rejected before it costs a failed pairing attempt, so parsing never throws.
 */
data class PairingPayload(
    val baseUrl: String,
    val code: String,
    val name: String = "",
) {
    /** The generated `toString` would leak the one-time code into any log line. */
    override fun toString(): String = "PairingPayload(baseUrl=$baseUrl, code=***, name=$name)"

    companion object {
        private const val MAX_LENGTH = 4096
        private const val SCHEME = "claudroid"
        private const val HOST = "pair"
        private val CODE_PATTERN = Regex("^[A-Z2-9]{8}$")

        /**
         * Parses a scanned QR. Returns null for anything that is not a v1
         * `claudroid://pair` URI with an http(s) base URL and an 8-char code.
         */
        fun tryParse(raw: String?): PairingPayload? {
            val text = raw?.trim() ?: return null
            if (text.isEmpty() || text.length > MAX_LENGTH) return null
            return try {
                parse(text)
            } catch (_: Exception) {
                // Untrusted input: broken percent escapes and incomplete UTF-8
                // must never escape the parser.
                null
            }
        }

        private fun parse(text: String): PairingPayload? {
            val separator = text.indexOf("://")
            if (separator <= 0) return null
            // Dart's Uri normalises scheme and host to lower case; the manual
            // parser is case-preserving, so comparisons ignore case explicitly.
            if (!text.substring(0, separator).equals(SCHEME, ignoreCase = true)) return null
            val rest = text.substring(separator + 3)

            val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
            val authority = if (authorityEnd < 0) rest else rest.substring(0, authorityEnd)
            if (!hostOf(authority).equals(HOST, ignoreCase = true)) return null

            val queryStart = rest.indexOf('?')
            val fragmentStart = rest.indexOf('#')
            // Without a query there is no url/code at all; a '#' before the '?'
            // means the query-looking text is really part of the fragment.
            if (queryStart < 0 || (fragmentStart in 0 until queryStart)) return null
            val queryEnd = if (fragmentStart > queryStart) fragmentStart else rest.length
            val params = parseQuery(rest.substring(queryStart + 1, queryEnd))

            val version = params["v"]
            if (version != null && version != "1") return null

            val baseUrl = (params["url"] ?: "").trim()
            if (!isValidBaseUrl(baseUrl)) return null

            val code = (params["code"] ?: "").trim().uppercase(Locale.ROOT)
            if (!CODE_PATTERN.matches(code)) return null

            val name = (params["name"] ?: "").trim()
            return PairingPayload(
                baseUrl = baseUrl.trimEnd('/'),
                code = code,
                name = name.take(40),
            )
        }

        private fun hostOf(authority: String): String? {
            if (authority.isEmpty()) return null
            val hostPort = authority.substringAfterLast('@')
            if (hostPort.isEmpty()) return null
            val colon = hostPort.indexOf(':')
            if (colon < 0) return hostPort
            val port = hostPort.substring(colon + 1)
            // Dart's Uri.parse throws on a non-numeric port; mirror that instead
            // of mistaking "pair:abc" for host "pair".
            if (port.isNotEmpty() && !port.all { it in '0'..'9' }) return null
            return hostPort.substring(0, colon)
        }

        private fun parseQuery(query: String): Map<String, String> {
            val params = LinkedHashMap<String, String>()
            for (part in query.split('&')) {
                if (part.isEmpty()) continue
                val eq = part.indexOf('=')
                // Dart's Uri skips a pair that starts with '='.
                if (eq == 0) continue
                val key = decodeQueryComponent(if (eq < 0) part else part.substring(0, eq))
                val value = if (eq < 0) "" else decodeQueryComponent(part.substring(eq + 1))
                params[key] = value
            }
            return params
        }

        /**
         * Decodes one query key/value the way Dart's `Uri` does, because both
         * frontends must agree on what a valid QR is: `+` means space, a `%`
         * that does not start a valid escape is taken literally (`%ZZ` stays
         * `%ZZ`, so a broken optional label does not lose valid pairing data),
         * and a valid escape that is not legal UTF-8 is fatal.
         */
        private fun decodeQueryComponent(raw: String): String {
            val bytes = ByteArrayOutputStream(raw.length)
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                when {
                    c == '+' -> {
                        bytes.write(' '.code)
                        i++
                    }
                    c == '%' && i + 2 < raw.length && isHex(raw[i + 1]) && isHex(raw[i + 2]) -> {
                        bytes.write((hexValue(raw[i + 1]) shl 4) or hexValue(raw[i + 2]))
                        i += 3
                    }
                    else -> {
                        // Copy whole code points so surrogate pairs stay intact.
                        val end = i + Character.charCount(raw.codePointAt(i))
                        bytes.write(raw.substring(i, end).toByteArray(Charsets.UTF_8))
                        i = end
                    }
                }
            }
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            return decoder.decode(ByteBuffer.wrap(bytes.toByteArray())).toString()
        }

        private fun isHex(c: Char): Boolean = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

        private fun hexValue(c: Char): Int = when (c) {
            in '0'..'9' -> c - '0'
            in 'a'..'f' -> c - 'a' + 10
            else -> c - 'A' + 10
        }

        /**
         * A base URL must be http(s) with a host and without query or fragment:
         * the client appends its own `/v1/...` paths. `java.net.URI` is stricter
         * than Dart's Uri (it rejects raw non-ASCII or underscore hosts), which
         * only affects hand-crafted QRs; rejecting those is safer here.
         */
        private fun isValidBaseUrl(url: String): Boolean {
            if (url.isEmpty()) return false
            val target = try {
                URI(url)
            } catch (_: Exception) {
                return false
            }
            val scheme = target.scheme ?: return false
            if (!scheme.equals("http", ignoreCase = true) &&
                !scheme.equals("https", ignoreCase = true)
            ) {
                return false
            }
            if (target.host.isNullOrEmpty()) return false
            // "http://host?" and "http://host#" report an empty string, not null.
            return target.rawQuery == null && target.rawFragment == null
        }
    }
}
