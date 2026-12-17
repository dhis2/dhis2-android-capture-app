package org.dhis2.mobile.aggregates.ui.body

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.aggregates.model.DataSetInstanceParameters
import org.dhis2.mobile.extensibility.host.data.CustomFormRepository
import org.dhis2.mobile.extensibility.host.domain.model.DataSetInstance
import org.dhis2.mobile.extensibility.host.domain.model.Extension
import org.dhis2.mobile.extensibility.host.domain.model.FailureReason
import org.dhis2.mobile.extensibility.host.domain.usecase.ResolveCustomForm
import org.dhis2.mobile.extensibility.host.renderer.CustomFormRenderer
import org.dhis2.mobile.extensibility.host.reporting.ExtensionFailureReporter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomFormBodyProviderTest {
    private val reported = mutableListOf<Pair<Extension, FailureReason>>()
    private val reporter = ExtensionFailureReporter { extension, reason -> reported += extension to reason }
    private val extension: Extension = Extension.CustomForm("dataSetUid")
    private val parameters = DataSetInstanceParameters("dataSetUid", "202601", "orgUnitUid", "aocUid", false)

    private val renderer =
        object : CustomFormRenderer {
            override fun deviceSupported() = true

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

    private fun provider(readForm: () -> String?) =
        CustomFormBodyProvider(
            resolveCustomForm =
                ResolveCustomForm(
                    repository =
                        object : CustomFormRepository {
                            override suspend fun customFormHtml(dataSetUid: String) = readForm()

                            override suspend fun isSecureServer() = true
                        },
                    renderer = renderer,
                    rule = null,
                    reporter = reporter,
                ),
            renderer = renderer,
            reporter = reporter,
        )

    @Test
    fun `a data set without a custom form keeps the native tables`() =
        runTest {
            assertNull(provider { null }.bodyFor(parameters))
            assertTrue(reported.isEmpty())
        }

    @Test
    fun `a custom form that cannot be read keeps the native tables`() =
        runTest {
            assertNull(provider { error("database closed") }.bodyFor(parameters))
            assertEquals(listOf(extension to FailureReason.CONTENT_UNREADABLE), reported)
        }

    @Test
    fun `a custom form that can be shown replaces the tables`() =
        runTest {
            assertNotNull(provider { "<input id=\"de-coc-val\"/>" }.bodyFor(parameters))
        }

    @Test
    fun `a form that fails while rendering is reported before the host switches to the native form`() {
        val events = mutableListOf<String>()

        provider { null }.reportThen(extension) { events += "host onFailed after ${reported.size} report" }(FailureReason.RENDER_TIMEOUT)

        assertEquals(listOf(extension to FailureReason.RENDER_TIMEOUT), reported)
        assertEquals(listOf("host onFailed after 1 report"), events)
    }
}
