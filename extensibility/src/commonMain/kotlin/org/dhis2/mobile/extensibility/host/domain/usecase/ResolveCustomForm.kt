package org.dhis2.mobile.extensibility.host.domain.usecase

import kotlinx.coroutines.CancellationException
import org.dhis2.mobile.commons.domain.UseCase
import org.dhis2.mobile.extensibility.host.data.CustomFormRepository
import org.dhis2.mobile.extensibility.host.domain.model.CustomFormContent
import org.dhis2.mobile.extensibility.host.domain.model.Extension
import org.dhis2.mobile.extensibility.host.domain.model.FailureReason
import org.dhis2.mobile.extensibility.host.domain.rule.CompatibilityRule
import org.dhis2.mobile.extensibility.host.renderer.CustomFormRenderer
import org.dhis2.mobile.extensibility.host.reporting.ExtensionFailureReporter

/**
 * Decides, each time a data set opens, whether it opens with its custom form. The input is the
 * data set uid. Only a success with a form opens the custom form; anything else loads the data
 * set table:
 * - success with null: the data set has no custom form (the default, not reported), or its form
 *   cannot be shown (reported);
 * - failure: loading the form failed for any other reason; it is reported and the error is
 *   returned.
 *
 * Nothing is stored between opens. Never throws: one extension's failure must not break the
 * screen or other extensions.
 */
class ResolveCustomForm(
    private val repository: CustomFormRepository,
    private val renderer: CustomFormRenderer,
    private val rule: CompatibilityRule<String>?,
    private val reporter: ExtensionFailureReporter,
) : UseCase<String, CustomFormContent?> {
    override suspend fun invoke(input: String): Result<CustomFormContent?> {
        val extension = Extension.CustomForm(input)
        return try {
            val html = repository.customFormHtml(input) ?: return Result.success(null)
            val failure =
                when {
                    html.isBlank() -> FailureReason.EMPTY_CONTENT
                    !repository.isSecureServer() -> FailureReason.INSECURE_SERVER
                    !renderer.deviceSupported() -> FailureReason.WEBVIEW_NOT_SUPPORTED
                    else -> rule?.check(html)
                }
            if (failure != null) {
                reporter.report(extension, failure)
                Result.success(null)
            } else {
                Result.success(CustomFormContent(extension, html))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            reporter.report(extension, FailureReason.CONTENT_UNREADABLE)
            Result.failure(e)
        }
    }
}
