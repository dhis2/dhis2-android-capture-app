package org.dhis2.mobile.extensibility.host.domain.rule

import org.dhis2.mobile.extensibility.host.domain.model.FailureReason

/**
 * A per-kind check that runs before an extension is shown.
 * No general versioning scheme: web content has no host version to compare against,
 * so each rule answers "usable or not, and why".
 */
fun interface CompatibilityRule<in C> {
    fun check(content: C): FailureReason?
}

/**
 * Rejects a custom form that tries to run script or embed other documents; the data set table
 * loads instead.
 *
 * This is a pre-filter that keeps unsupported forms out early, not a sanitizer: pattern
 * matching on HTML cannot be complete, so the renderer must still run forms with JavaScript
 * disabled or under a content security policy that forbids inline script.
 *
 * Character references (`&#x61;`, `&#97;`, `&colon;`…) are decoded before matching, and URL
 * schemes are matched with the whitespace and control characters browsers ignore inside them,
 * so encoded or split keywords are still found.
 */
class NoFormScripts : CompatibilityRule<String> {
    override fun check(content: String): FailureReason? {
        val decoded = decode(content)
        return if (SCRIPTED.any { it.containsMatchIn(decoded) }) FailureReason.UNSUPPORTED_FEATURE else null
    }

    private fun decode(content: String): String =
        content
            .replace(HEX_REFERENCE) { toChar(it, it.groupValues[1].toIntOrNull(16)) }
            .replace(DECIMAL_REFERENCE) { toChar(it, it.groupValues[1].toIntOrNull()) }
            .replace(NAMED_REFERENCE) { NAMED[it.groupValues[1].lowercase()] ?: it.value }

    private fun toChar(
        match: MatchResult,
        code: Int?,
    ): String = if (code != null && code in 0..0xFFFF) Char(code).toString() else match.value

    private companion object {
        val HEX_REFERENCE = Regex("""&#x([0-9a-f]{1,6});?""", RegexOption.IGNORE_CASE)
        val DECIMAL_REFERENCE = Regex("""&#([0-9]{1,7});?""")
        val NAMED_REFERENCE = Regex("""&([a-z]+);""", RegexOption.IGNORE_CASE)
        val NAMED = mapOf("colon" to ":", "tab" to "\t", "newline" to "\n", "sol" to "/")

        // Whitespace and control characters, which browsers ignore inside a URL scheme.
        const val INVISIBLE = """[\s\x00-\x1F\x7F]*"""

        fun scheme(name: String): Regex =
            Regex(
                name.map { Regex.escape(it.toString()) }.joinToString(INVISIBLE) + INVISIBLE + ":",
                RegexOption.IGNORE_CASE,
            )

        val SCRIPTED =
            listOf(
                Regex("""<\s*script\b""", RegexOption.IGNORE_CASE),
                // Elements that load or embed another document, or redirect the page.
                Regex("""<\s*(iframe|frame|frameset|object|embed|applet|base|meta)\b""", RegexOption.IGNORE_CASE),
                // Event handlers, separated from the tag name or previous attribute by space, / or a quote.
                Regex("""<[a-z][^>]*[\s/"']on[a-z]+\s*=""", RegexOption.IGNORE_CASE),
                Regex("""[\s/"']srcdoc\s*=""", RegexOption.IGNORE_CASE),
                // Script URLs in any attribute (href, src, action, formaction, data…).
                scheme("javascript"),
                scheme("vbscript"),
                Regex("""data\s*:\s*text/html""", RegexOption.IGNORE_CASE),
            )
    }
}
