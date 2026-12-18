package org.dhis2.mobile.commons.reporting

/**
 * Crash reporting. Implementations must not send data values, server names or other details that
 * can identify a person, a server or a device.
 */
interface CrashReportController {
    fun init()

    fun close()

    fun trackServer(serverDhisVersion: String?)

    /** Forgets the server set by [trackServer], so the next account's reports don't carry it. */
    fun clearServer()

    fun trackError(exception: Exception)
}
