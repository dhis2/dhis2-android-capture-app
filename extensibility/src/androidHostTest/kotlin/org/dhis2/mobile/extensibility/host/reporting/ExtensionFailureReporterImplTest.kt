package org.dhis2.mobile.extensibility.host.reporting

import org.dhis2.mobile.commons.reporting.MetricAttributes
import org.dhis2.mobile.commons.reporting.MetricsReporter
import org.dhis2.mobile.extensibility.host.domain.model.Extension
import org.dhis2.mobile.extensibility.host.domain.model.FailureReason
import org.junit.Test
import kotlin.test.assertEquals

class ExtensionFailureReporterImplTest {
    private val metrics = RecordingMetricsReporter()
    private val reporter = ExtensionFailureReporterImpl(metrics)

    @Test
    fun `a custom form failure is counted once with its feature, type and reason`() {
        reporter.report(Extension.CustomForm(dataSetUid = "dataSetUid"), FailureReason.INSECURE_SERVER)

        assertEquals(
            listOf(
                ExtensionFailureReporterImpl.METRIC_NAME to
                    mapOf(
                        MetricAttributes.FEATURE to "dataset",
                        MetricAttributes.EXTENSION_TYPE to "custom_form",
                        MetricAttributes.FAILURE_REASON to "insecure_server",
                    ),
            ),
            metrics.counted,
        )
    }

    @Test
    fun `every failure reason is sent as its fixed snake_case value`() {
        val expected =
            mapOf(
                FailureReason.INSECURE_SERVER to "insecure_server",
                FailureReason.WEBVIEW_NOT_SUPPORTED to "webview_not_supported",
                FailureReason.UNSUPPORTED_FEATURE to "unsupported_feature",
                FailureReason.EMPTY_CONTENT to "empty_content",
                FailureReason.CONTENT_UNREADABLE to "content_unreadable",
                FailureReason.RENDER_TIMEOUT to "render_timeout",
                FailureReason.RENDERER_CRASHED to "renderer_crashed",
                FailureReason.SCRIPT_ERROR to "script_error",
            )

        FailureReason.entries.forEach { reporter.report(Extension.CustomForm("uid"), it) }

        assertEquals(
            FailureReason.entries.map { expected.getValue(it) },
            metrics.counted.map { (_, attributes) -> attributes.getValue(MetricAttributes.FAILURE_REASON) },
        )
    }

    @Test
    fun `the data set uid is never sent as an attribute`() {
        reporter.report(Extension.CustomForm(dataSetUid = "secretUid"), FailureReason.SCRIPT_ERROR)

        val (_, attributes) = metrics.counted.single()
        assertEquals(false, attributes.values.contains("secretUid"))
    }

    private class RecordingMetricsReporter : MetricsReporter {
        val counted = mutableListOf<Pair<String, Map<String, String>>>()

        override fun count(
            name: String,
            attributes: Map<String, String>,
        ) {
            counted += name to attributes
        }
    }
}
