package org.dhis2.usescases.development

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.sentry.Sentry
import org.dhis2.mobile.commons.reporting.MetricsReporter
import org.dhis2.mobile.extensibility.host.data.CustomFormRepository
import org.dhis2.mobile.extensibility.host.domain.model.DataSetInstance
import org.dhis2.mobile.extensibility.host.domain.model.FailureReason
import org.dhis2.mobile.extensibility.host.domain.rule.NoFormScripts
import org.dhis2.mobile.extensibility.host.domain.usecase.ResolveCustomForm
import org.dhis2.mobile.extensibility.host.renderer.CustomFormRenderer
import org.dhis2.mobile.extensibility.host.reporting.ExtensionFailureReporterImpl
import timber.log.Timber

/**
 * TEMPORARY, remove before merging: runs [ResolveCustomForm] twice with fake inputs that fail,
 * so the real reporter sends two `extension.failure` metrics to Sentry:
 * - an http server: `failure.reason = insecure_server`
 * - a form with a script: `failure.reason = unsupported_feature`
 *
 * Only the repository and the renderer are fakes; the compatibility rule, the reporter,
 * [MetricsReporter] and Sentry's consent check are the real ones.
 */
class CustomFormMetricsSmokeTest(
    private val metrics: MetricsReporter,
) {
    suspend fun run() {
        val reporter = ExtensionFailureReporterImpl(metrics)

        val insecureServer =
            ResolveCustomForm(
                repository = FakeRepository(html = "<p>A custom form</p>", secure = false),
                renderer = FakeRenderer,
                rule = NoFormScripts(),
                reporter = reporter,
            )
        val scriptedForm =
            ResolveCustomForm(
                repository = FakeRepository(html = "<form><script>alert(1)</script></form>", secure = true),
                renderer = FakeRenderer,
                rule = NoFormScripts(),
                reporter = reporter,
            )

        Timber.d("Custom form smoke test: ${insecureServer(DATA_SET_UID)}")
        Timber.d("Custom form smoke test: ${scriptedForm(DATA_SET_UID)}")

        // Metrics are sent in batches; flush so they reach Sentry now. Blocks up to 5 s.
        Sentry.flush(FLUSH_TIMEOUT_MILLIS)
    }

    private class FakeRepository(
        private val html: String,
        private val secure: Boolean,
    ) : CustomFormRepository {
        override suspend fun customFormHtml(dataSetUid: String): String = html // conventions:allow fake, no I/O

        override suspend fun isSecureServer(): Boolean = secure // conventions:allow fake, no I/O
    }

    private object FakeRenderer : CustomFormRenderer {
        override fun deviceSupported(): Boolean = true

        @Composable
        override fun Render(
            html: String,
            instance: DataSetInstance,
            modifier: Modifier,
            contentPadding: PaddingValues,
            editable: Boolean,
            reloadKey: Int,
            saveValue: suspend (dataElementUid: String, categoryOptionComboUid: String, value: String?) -> String?,
            openInput: (dataElementUid: String, categoryOptionComboUid: String, fieldOrder: List<Pair<String, String>>) -> Unit,
            onFailed: (FailureReason) -> Unit,
        ) = Unit
    }

    private companion object {
        const val DATA_SET_UID = "smokeTestDataSet"
        const val FLUSH_TIMEOUT_MILLIS = 5_000L
    }
}
