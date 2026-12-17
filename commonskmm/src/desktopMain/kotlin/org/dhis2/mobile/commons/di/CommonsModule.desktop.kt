package org.dhis2.mobile.commons.di

import org.dhis2.mobile.commons.reporting.MetricsReporter
import org.dhis2.mobile.commons.reporting.NoOpMetricsReporter
import org.koin.core.module.Module
import org.koin.dsl.module

actual val commonsModule: Module
    get() =
        module {
            includes(sharedCommonsModule, sdklessCommonsModule)
            single<MetricsReporter> { NoOpMetricsReporter }
        }
