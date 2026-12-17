package org.dhis2.mobile.commons.reporting

interface CrashReportController {
    fun init()

    fun close()

    fun trackServer(serverDhisVersion: String?)

    /** Forgets the server set by [trackServer], so the next account's reports don't carry it. */
    fun clearServer()

    fun trackError(
        exception: Exception,
        message: String?,
    )

    fun addBreadCrumb(
        category: String,
        message: String,
    )
}
