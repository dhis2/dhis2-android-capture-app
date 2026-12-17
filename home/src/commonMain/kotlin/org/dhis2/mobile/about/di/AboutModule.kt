package org.dhis2.mobile.about.di

import org.dhis2.mobile.about.domain.usecase.GetAboutDetails
import org.dhis2.mobile.about.domain.usecase.GetAvailableOrgUnits
import org.dhis2.mobile.about.ui.viewmodel.AboutViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Per-platform binding of the About repository. */
internal expect val aboutDataModule: Module

/**
 * Koin bindings of the About screen. On Android the host app must also provide an
 * [org.dhis2.mobile.about.domain.model.AppBuildInfo].
 */
val aboutModule =
    module {
        includes(aboutDataModule)
        factoryOf(::GetAboutDetails)
        factoryOf(::GetAvailableOrgUnits)
        viewModelOf(::AboutViewModel)
    }
