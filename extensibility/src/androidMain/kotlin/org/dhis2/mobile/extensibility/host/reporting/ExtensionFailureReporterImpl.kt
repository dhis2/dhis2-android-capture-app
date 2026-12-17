package org.dhis2.mobile.extensibility.host.reporting

import org.dhis2.mobile.commons.reporting.Feature
import org.dhis2.mobile.commons.reporting.MetricAttributes
import org.dhis2.mobile.commons.reporting.MetricsReporter
import org.dhis2.mobile.extensibility.host.domain.model.Extension
import org.dhis2.mobile.extensibility.host.domain.model.ExtensionTarget
import org.dhis2.mobile.extensibility.host.domain.model.ExtensionType
import org.dhis2.mobile.extensibility.host.domain.model.FailureReason
import timber.log.Timber

/**
 * Counts each extension failure as an `extension.failure` metric, grouped by where the extension
 * runs, its type and why it failed. Also logs the failure, so a developer still sees why the
 * data set table loaded instead of the custom form.
 *
 * The extension id (the data set uid) is only logged, never sent: uids differ on every server
 * and would make the attribute unusable for grouping.
 */
class ExtensionFailureReporterImpl(
    private val metrics: MetricsReporter,
) : ExtensionFailureReporter {
    override fun report(
        extension: Extension,
        reason: FailureReason,
    ) {
        Timber.e("extension ${extension.id} failed: $reason")
        metrics.count(
            name = METRIC_NAME,
            attributes =
                mapOf(
                    MetricAttributes.FEATURE to extension.target.feature().value,
                    MetricAttributes.EXTENSION_TYPE to extension.type.metricValue(),
                    MetricAttributes.FAILURE_REASON to reason.metricValue(),
                ),
        )
    }

    companion object {
        const val METRIC_NAME = "extension.failure"
    }
}

private fun ExtensionTarget.feature(): Feature =
    when (this) {
        is ExtensionTarget.DataSet -> Feature.DATASET
    }

// Written out instead of name.lowercase(), so renaming an enum constant never changes what
// Sentry receives and existing dashboards and alerts keep working. Adding an enum constant
// breaks the build here until it gets its own value.
private fun ExtensionType.metricValue(): String =
    when (this) {
        ExtensionType.CUSTOM_FORM -> "custom_form"
    }

private fun FailureReason.metricValue(): String =
    when (this) {
        FailureReason.INSECURE_SERVER -> "insecure_server"
        FailureReason.WEBVIEW_NOT_SUPPORTED -> "webview_not_supported"
        FailureReason.UNSUPPORTED_FEATURE -> "unsupported_feature"
        FailureReason.EMPTY_CONTENT -> "empty_content"
        FailureReason.CONTENT_UNREADABLE -> "content_unreadable"
        FailureReason.RENDER_TIMEOUT -> "render_timeout"
        FailureReason.RENDERER_CRASHED -> "renderer_crashed"
        FailureReason.SCRIPT_ERROR -> "script_error"
    }
