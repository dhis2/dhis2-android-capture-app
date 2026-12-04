package org.dhis2.mobile.home.di

import org.dhis2.mobile.about.di.aboutModule
import org.koin.dsl.module

/**
 * Koin bindings of the `home` module, for the host app to load. On Android the host app must
 * also provide an [org.dhis2.mobile.about.domain.model.AppBuildInfo].
 */
val homeModule =
    module {
        includes(aboutModule)
    }
