package org.dhis2.mobile.commons.reporting

import io.sentry.metrics.IMetricsApi
import io.sentry.metrics.SentryMetricsParameters
import org.junit.Test
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.isNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import kotlin.test.assertEquals

class MetricsReporterImplTest {
    private val metricsApi: IMetricsApi = mock()
    private val reporter = MetricsReporterImpl(metricsApi = { metricsApi })

    @Test
    fun `count sends one occurrence with its attributes and no unit`() {
        reporter.count(
            name = "extension.failure",
            attributes = mapOf("app.feature" to "dataset", "failure.reason" to "script_error"),
        )

        val parameters = argumentCaptor<SentryMetricsParameters>()
        verify(metricsApi).count(eq("extension.failure"), eq(1.0), isNull(), parameters.capture())
        assertEquals(
            mapOf("app.feature" to "dataset", "failure.reason" to "script_error"),
            parameters.firstValue.attributes
                ?.attributes
                ?.mapValues { it.value.value },
        )
    }
}
