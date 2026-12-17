package org.dhis2.mobile.aggregates.ui.body

import org.dhis2.mobile.aggregates.model.DataSetInstanceParameters
import org.dhis2.mobile.extensibility.host.domain.model.DataSetInstance
import org.dhis2.mobile.extensibility.host.domain.model.Extension
import org.dhis2.mobile.extensibility.host.domain.model.FailureReason
import org.dhis2.mobile.extensibility.host.domain.usecase.ResolveCustomForm
import org.dhis2.mobile.extensibility.host.renderer.CustomFormRenderer
import org.dhis2.mobile.extensibility.host.reporting.ExtensionFailureReporter

/**
 * Replaces the tables with the data set's custom form when it has one that can be shown.
 * [ResolveCustomForm] decides and reports why a form cannot be shown; the [renderer] draws it.
 */
internal class CustomFormBodyProvider(
    private val resolveCustomForm: ResolveCustomForm,
    private val renderer: CustomFormRenderer,
    private val reporter: ExtensionFailureReporter,
) : DataSetInstanceBodyProvider {
    override suspend fun bodyFor(parameters: DataSetInstanceParameters): DataSetInstanceBody? {
        val form = resolveCustomForm(parameters.dataSetUid).getOrNull() ?: return null
        val instance =
            DataSetInstance(
                dataSetUid = parameters.dataSetUid,
                periodId = parameters.periodId,
                organisationUnitUid = parameters.organisationUnitUid,
                attributeOptionComboUid = parameters.attributeOptionComboUid,
            )
        return DataSetInstanceBody { modifier, contentPadding, editable, reloadKey, valuesKey, saveValue, openInput, onFailed ->
            renderer.Render(
                html = form.html,
                instance = instance,
                modifier = modifier,
                contentPadding = contentPadding,
                editable = editable,
                reloadKey = reloadKey,
                valuesKey = valuesKey,
                saveValue = saveValue,
                openInput = openInput,
                onFailed = reportThen(form.extension, onFailed),
            )
        }
    }

    /** A form that fails while it renders is reported before the host switches to the native form. */
    internal fun reportThen(
        extension: Extension,
        onFailed: () -> Unit,
    ): (FailureReason) -> Unit =
        { reason ->
            reporter.report(extension, reason)
            onFailed()
        }
}
