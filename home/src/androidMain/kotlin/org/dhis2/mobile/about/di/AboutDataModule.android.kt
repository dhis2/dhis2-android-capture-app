package org.dhis2.mobile.about.di

import org.dhis2.mobile.about.data.AboutRepository
import org.dhis2.mobile.about.data.AboutRepositoryImpl
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val aboutDataModule: Module =
    module {
        single<AboutRepository> {
            AboutRepositoryImpl(
                d2 = get(),
                appBuildInfo = get(),
                domainErrorMapper = get(),
                dispatcher = get(),
            )
        }
    }
