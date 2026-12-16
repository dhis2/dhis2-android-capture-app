package org.dhis2.mobile.commons.reporting

import io.sentry.Sentry
import io.sentry.metrics.IMetricsApi
import io.sentry.metrics.SentryMetricsParameters

class MetricsReporterImpl(
    private val metricsApi: () -> IMetricsApi = { Sentry.metrics() },
) : MetricsReporter {
    override fun count(
        name: String,
        attributes: Map<String, String>,
    ) {
        metricsApi().count(name, 1.0, null, attributes.toParameters())
    }

    private fun Map<String, String>.toParameters(): SentryMetricsParameters = SentryMetricsParameters.create(this)
}
