package org.dhis2.mobile.extensibility.host.domain.usecase

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.extensibility.host.data.CustomFormRepository
import org.dhis2.mobile.extensibility.host.domain.model.CustomFormContent
import org.dhis2.mobile.extensibility.host.domain.model.DataSetInstance
import org.dhis2.mobile.extensibility.host.domain.model.Extension
import org.dhis2.mobile.extensibility.host.domain.model.FailureReason
import org.dhis2.mobile.extensibility.host.domain.rule.NoFormScripts
import org.dhis2.mobile.extensibility.host.renderer.CustomFormRenderer
import org.dhis2.mobile.extensibility.host.reporting.ExtensionFailureReporter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ResolveCustomFormTest {
    private val dataSetUid = "BfMAe6Itzgt"
    private val extension: Extension = Extension.CustomForm(dataSetUid)
    private val reported = mutableListOf<Pair<Extension, FailureReason>>()

    private fun resolveCustomForm(
        repository: CustomFormRepository = FakeCustomFormRepository(html = "<p>form</p>"),
        deviceSupported: Boolean = true,
    ) = ResolveCustomForm(
        repository = repository,
        renderer = FakeCustomFormRenderer(deviceSupported),
        rule = NoFormScripts(),
        reporter = ExtensionFailureReporter { extension, reason -> reported += extension to reason },
    )

    @Test
    fun `a data set without a custom form opens natively and nothing is reported`() =
        runTest {
            val result = resolveCustomForm(FakeCustomFormRepository(html = null))(dataSetUid)

            assertNull(result.getOrThrow())
            assertTrue(reported.isEmpty())
        }

    @Test
    fun `a supported custom form is returned and nothing is reported`() =
        runTest {
            val result = resolveCustomForm()(dataSetUid)

            assertEquals(CustomFormContent(extension, "<p>form</p>"), result.getOrThrow())
            assertTrue(reported.isEmpty())
        }

    @Test
    fun `an empty form opens natively and is reported as empty content`() =
        runTest {
            val result = resolveCustomForm(FakeCustomFormRepository(html = "  "))(dataSetUid)

            assertNull(result.getOrThrow())
            assertEquals(listOf(extension to FailureReason.EMPTY_CONTENT), reported)
        }

    @Test
    fun `a form from a server not reached over https opens natively and is reported`() =
        runTest {
            val result = resolveCustomForm(FakeCustomFormRepository(html = "<p/>", secureServer = false))(dataSetUid)

            assertNull(result.getOrThrow())
            assertEquals(listOf(extension to FailureReason.INSECURE_SERVER), reported)
        }

    @Test
    fun `a device whose WebView is not supported opens natively and is reported`() =
        runTest {
            val result = resolveCustomForm(deviceSupported = false)(dataSetUid)

            assertNull(result.getOrThrow())
            assertEquals(listOf(extension to FailureReason.WEBVIEW_NOT_SUPPORTED), reported)
        }

    @Test
    fun `a form with scripts opens natively and is reported as unsupported`() =
        runTest {
            val html = """<input id="a-b-val"/><script>dhis2.util.on('formReady', f)</script>"""

            val result = resolveCustomForm(FakeCustomFormRepository(html = html))(dataSetUid)

            assertNull(result.getOrThrow())
            assertEquals(listOf(extension to FailureReason.UNSUPPORTED_FEATURE), reported)
        }

    @Test
    fun `an unreadable form fails and is reported on every open`() =
        runTest {
            val error = IllegalStateException("db")
            val resolve = resolveCustomForm(FakeCustomFormRepository(failure = error))

            val first = resolve(dataSetUid)
            val second = resolve(dataSetUid)

            assertEquals(error, first.exceptionOrNull())
            assertEquals(error, second.exceptionOrNull())
            assertEquals(List(2) { extension to FailureReason.CONTENT_UNREADABLE }, reported)
        }

    @Test
    fun `a failure checking the server fails as unreadable content`() =
        runTest {
            val error = IllegalStateException("account")
            val repository = FakeCustomFormRepository(html = "<p/>", secureServerFailure = error)

            val result = resolveCustomForm(repository)(dataSetUid)

            assertIs<IllegalStateException>(result.exceptionOrNull())
            assertEquals(listOf(extension to FailureReason.CONTENT_UNREADABLE), reported)
        }

    @Test
    fun `cancellation is rethrown and not reported`() =
        runTest {
            val repository = FakeCustomFormRepository(failure = CancellationException("left the screen"))

            assertFailsWith<CancellationException> { resolveCustomForm(repository)(dataSetUid) }
            assertTrue(reported.isEmpty())
        }
}

private class FakeCustomFormRepository(
    private val html: String? = null,
    private val secureServer: Boolean = true,
    private val failure: Exception? = null,
    private val secureServerFailure: Exception? = null,
) : CustomFormRepository {
    override suspend fun customFormHtml(dataSetUid: String): String? {
        failure?.let { throw it }
        return html
    }

    override suspend fun isSecureServer(): Boolean {
        secureServerFailure?.let { throw it }
        return secureServer
    }
}

private class FakeCustomFormRenderer(
    private val supported: Boolean,
) : CustomFormRenderer {
    override fun deviceSupported() = supported

    @Composable
    override fun Render(
        html: String,
        instance: DataSetInstance,
        modifier: Modifier,
        contentPadding: PaddingValues,
        editable: Boolean,
        reloadKey: Int,
        valuesKey: Int,
        saveValue: suspend (dataElementUid: String, categoryOptionComboUid: String, value: String?) -> String?,
        openInput: (dataElementUid: String, categoryOptionComboUid: String, fieldOrder: List<Pair<String, String>>) -> Unit,
        onFailed: (FailureReason) -> Unit,
    ) = Unit
}
