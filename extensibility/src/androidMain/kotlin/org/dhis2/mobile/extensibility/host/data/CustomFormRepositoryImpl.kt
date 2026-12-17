package org.dhis2.mobile.extensibility.host.data

import kotlinx.coroutines.withContext
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.commons.error.withDomainErrors
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.common.FormType

/**
 * Reads the custom form the SDK stored with the data set's metadata (B2). Nothing to refresh
 * after sync: it is read every time the data set opens, by uid, so only one form's HTML is loaded.
 */
class CustomFormRepositoryImpl(
    private val d2: D2,
    private val dispatcher: Dispatcher,
    private val domainErrorMapper: DomainErrorMapper,
) : CustomFormRepository {
    override suspend fun customFormHtml(dataSetUid: String): String? =
        withContext(dispatcher.io) {
            domainErrorMapper.withDomainErrors {
                val dataSet =
                    d2
                        .dataSetModule()
                        .dataSets()
                        .uid(dataSetUid)
                        .suspendGet()
                if (dataSet?.formType() != FormType.CUSTOM) return@withDomainErrors null
                dataSet.dataEntryForm()?.uid()?.let {
                    d2
                        .dataEntryFormModule()
                        .dataEntryForms()
                        .uid(it)
                        .suspendGet()
                        ?.htmlCode()
                        .orEmpty()
                } ?: ""
            }
        }

    /**
     * Checks the server URL the app is logged in to (where metadata is downloaded from), not the
     * base URL the server reports about itself, which can differ behind a proxy.
     */
    override suspend fun isSecureServer(): Boolean =
        withContext(dispatcher.io) {
            domainErrorMapper.withDomainErrors {
                d2
                    .userModule()
                    .accountManager()
                    .suspendGetCurrentAccount()
                    ?.serverUrl()
                    ?.startsWith("https://", ignoreCase = true) == true
            }
        }
}
