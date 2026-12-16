package org.dhis2.mobile.extensibility.host.di

import org.dhis2.mobile.extensibility.host.data.CustomFormRepository
import org.dhis2.mobile.extensibility.host.data.UnsupportedPlatformCustomFormRepository
import org.dhis2.mobile.extensibility.host.reporting.ExtensionFailureReporter
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val extensionHostPlatformModule: Module =
    module {
        factory<CustomFormRepository> { UnsupportedPlatformCustomFormRepository() }
        single { ExtensionHostConfig(log = { println("ExtensionHost: $it") }) }
        factory<ExtensionFailureReporter> { logOnlyFailureReporter(get<ExtensionHostConfig>().log) }
    }
