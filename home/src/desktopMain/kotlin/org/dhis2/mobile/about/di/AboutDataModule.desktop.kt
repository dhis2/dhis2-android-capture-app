package org.dhis2.mobile.about.di

import org.dhis2.mobile.about.data.AboutRepository
import org.dhis2.mobile.about.data.FakeAboutRepository
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val aboutDataModule: Module =
    module {
        factory<AboutRepository> { FakeAboutRepository() }
    }
