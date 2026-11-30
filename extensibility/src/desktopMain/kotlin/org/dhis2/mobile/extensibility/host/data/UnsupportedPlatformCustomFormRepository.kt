package org.dhis2.mobile.extensibility.host.data

/**
 * Custom forms are not available on desktop yet. Every call fails, so `ResolveCustomForm`
 * reports the failure and the data set table loads instead.
 */
class UnsupportedPlatformCustomFormRepository : CustomFormRepository {
    override suspend fun customFormHtml(dataSetUid: String): String? = unsupported()

    override suspend fun isSecureServer(): Boolean = unsupported()

    private fun unsupported(): Nothing = throw UnsupportedOperationException(MESSAGE)

    private companion object {
        const val MESSAGE = "Custom forms: platform not currently supported"
    }
}
