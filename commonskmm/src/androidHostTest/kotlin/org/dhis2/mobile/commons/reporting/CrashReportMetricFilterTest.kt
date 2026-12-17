package org.dhis2.mobile.commons.reporting

import io.sentry.SentryLogEventAttributeValue
import io.sentry.SentryMetricsEvent
import io.sentry.protocol.SentryId
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class CrashReportMetricFilterTest {
    @Test
    fun `without consent the metric is dropped`() {
        assertNull(filterMetric(metricWith("app.feature", "user.id"), consentGranted = false))
    }

    @Test
    fun `with consent the identifying and duplicate attributes are removed`() {
        val metric =
            metricWith(
                "user.id",
                "user.name",
                "user.email",
                "device.family",
                "device.model",
                "os.version",
                "app.feature",
            )

        val filtered = assertNotNull(filterMetric(metric, consentGranted = true))

        assertSame(metric, filtered)
        assertEquals<Set<String>?>(setOf("device.model", "os.version", "app.feature"), filtered.attributes?.keys)
    }

    @Test
    fun `a metric without attributes is sent unchanged`() {
        val metric = SentryMetricsEvent(SentryId(), 0.0, "extension.failure", "counter", 1.0)

        assertSame(metric, filterMetric(metric, consentGranted = true))
    }

    @Test
    fun `minor version keeps the major and minor parts only`() {
        assertEquals("2.41", minorVersion("2.41.3"))
        assertEquals("2.42", minorVersion("2.42"))
        assertEquals("2.40", minorVersion("2.40.1.2"))
        assertEquals("2", minorVersion("2"))
    }

    private fun metricWith(vararg keys: String) =
        SentryMetricsEvent(SentryId(), 0.0, "extension.failure", "counter", 1.0).apply {
            attributes = keys.associateWith { SentryLogEventAttributeValue("string", "value") }.toMutableMap()
        }
}
