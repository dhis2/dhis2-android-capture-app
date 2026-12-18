package org.dhis2.commons.reporting

import dagger.Module
import dagger.Provides
import org.dhis2.mobile.commons.reporting.CrashReportController
import org.koin.mp.KoinPlatform.getKoin
import javax.inject.Singleton

/** Exposes Koin's [CrashReportController] to the Dagger graph, so there is a single instance. */
@Module
class CrashReportModule internal constructor() {
    @Provides
    @Singleton
    fun provideCrashReportController(): CrashReportController = getKoin().get()
}
