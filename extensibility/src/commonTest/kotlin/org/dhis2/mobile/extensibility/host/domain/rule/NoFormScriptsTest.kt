package org.dhis2.mobile.extensibility.host.domain.rule

import org.dhis2.mobile.extensibility.host.domain.model.FailureReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoFormScriptsTest {
    private val rule = NoFormScripts()

    @Test
    fun `a plain HTML form is accepted`() {
        val html =
            """
            <table><tr><td>Doses</td>
            <td><input id="s46m5MS0hxu-Prlt0C1RF0s-val" name="entryfield" title="Doses"/></td></tr></table>
            <a href="https://dhis2.org">help</a><p>Use the onboarding guide; on=off is fine as text.</p>
            """.trimIndent()

        assertNull(rule.check(html))
    }

    @Test
    fun `an image embedded as a data URL is accepted`() {
        assertNull(rule.check("<img src=\"data:image/png;base64,iVBORw0KGgo=\" alt=\"logo\">"))
    }

    @Test
    fun `a script tag is rejected`() {
        assertUnsupported("<SCRIPT src=\"form.js\"></SCRIPT>")
        assertUnsupported("< script>alert(1)</script>")
    }

    @Test
    fun `elements that embed or redirect to another document are rejected`() {
        listOf(
            "<iframe src=\"x\"></iframe>",
            "<frameset><frame src=\"x\"></frameset>",
            "<applet code=\"x\"></applet>",
            "<object data=\"x\"></object>",
            "<embed src=\"x\">",
            "<base href=\"https://evil\">",
            "<meta http-equiv=\"refresh\" content=\"0;url=x\">",
        ).forEach(::assertUnsupported)
    }

    @Test
    fun `event handler attributes are rejected`() {
        assertUnsupported("<input id=\"a-b-val\" onchange=\"save()\"/>")
        assertUnsupported("<img/onerror=alert(1) src=x>")
        assertUnsupported("<div title=\"x\"onclick = \"f()\">")
    }

    @Test
    fun `srcdoc is rejected`() {
        assertUnsupported("<div srcdoc=\"<p>x</p>\"></div>")
    }

    @Test
    fun `script URLs are rejected even when encoded or split`() {
        listOf(
            "<a href=\"javascript:alert(1)\">x</a>",
            "<a href=\"JaVaScRiPt:alert(1)\">x</a>",
            "<a href=\"java\tscript:alert(1)\">x</a>",
            "<a href=\"&#106;avascript:alert(1)\">x</a>",
            "<a href=\"&#x6A;avascript&colon;alert(1)\">x</a>",
            "<a href=\"&#106avascript:alert(1)\">x</a>",
            "<a href=\"java&Tab;script:alert(1)\">x</a>",
            "<a href=\"java&NewLine;script:alert(1)\">x</a>",
            "<a href=\"data:text&sol;html,x\">x</a>",
            "<a href=\"vbscript:msgbox\">x</a>",
            "<a href=\"data:text/html;base64,PHNjcmlwdD4=\">x</a>",
        ).forEach(::assertUnsupported)
    }

    private fun assertUnsupported(html: String) {
        assertEquals(FailureReason.UNSUPPORTED_FEATURE, rule.check(html), html)
    }
}
