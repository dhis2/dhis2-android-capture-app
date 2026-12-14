package org.dhis2.mobile.commons.di

import org.dhis2.mobile.commons.customintents.CustomIntentRepository
import org.dhis2.mobile.commons.customintents.CustomIntentRepositoryImpl
import org.dhis2.mobile.commons.data.TableDimensionRepository
import org.dhis2.mobile.commons.data.TableDimensionRepositoryImpl
import org.dhis2.mobile.commons.data.ValueParser
import org.dhis2.mobile.commons.data.ValueParserImpl
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.commons.featureconfig.data.FeatureConfigRepository
import org.dhis2.mobile.commons.featureconfig.data.FeatureConfigRepositoryImpl
import org.dhis2.mobile.commons.files.FileHandler
import org.dhis2.mobile.commons.files.FileHandlerImpl
import org.dhis2.mobile.commons.network.NetworkStatusProvider
import org.dhis2.mobile.commons.network.NetworkStatusProviderImpl
import org.dhis2.mobile.commons.notifications.NotificationManager
import org.dhis2.mobile.commons.notifications.NotificationManagerImpl
import org.dhis2.mobile.commons.providers.CustomLabelProvider
import org.dhis2.mobile.commons.providers.CustomLabelProviderImpl
import org.dhis2.mobile.commons.providers.PreferenceProvider
import org.dhis2.mobile.commons.providers.PreferenceProviderImpl
import org.dhis2.mobile.commons.reporting.AppFlavor
import org.dhis2.mobile.commons.reporting.CrashReportController
import org.dhis2.mobile.commons.reporting.CrashReportControllerImpl
import org.dhis2.mobile.commons.reporting.MetricsReporter
import org.dhis2.mobile.commons.reporting.MetricsReporterImpl
import org.dhis2.mobile.commons.resources.D2ErrorMessageProvider
import org.dhis2.mobile.commons.resources.D2ErrorMessageProviderImpl
import org.koin.core.module.Module
import org.koin.dsl.module

actual val commonsModule: Module
    get() =
        module {
            includes(sharedCommonsModule)

            single<ValueParser> {
                ValueParserImpl(get())
            }
            single<CustomIntentRepository> {
                CustomIntentRepositoryImpl(get())
            }
            single<FileHandler> {
                FileHandlerImpl(get())
            }
            single<CrashReportController> {
                CrashReportControllerImpl(
                    context = get(),
                    sentryDsn = getProperty("sentryDsn", ""),
                    appFlavor = AppFlavor.fromBuildFlavor(getProperty("appFlavor", "")),
                )
            }
            single<MetricsReporter> {
                MetricsReporterImpl()
            }

            single<NetworkStatusProvider> {
                NetworkStatusProviderImpl(get())
            }

            single<PreferenceProvider> {
                PreferenceProviderImpl(get())
            }

            single<NotificationManager> {
                NotificationManagerImpl(get())
            }

            factory<D2ErrorMessageProvider> {
                D2ErrorMessageProviderImpl()
            }

            factory<TableDimensionRepository> { params ->
                TableDimensionRepositoryImpl(get(), params.get())
            }
            factory<DomainErrorMapper> {
                DomainErrorMapper(
                    d2ErrorMessageProvider = get(),
                    networkStatusProvider = get(),
                )
            }

            single<FeatureConfigRepository> {
                FeatureConfigRepositoryImpl(get())
            }

            single<CustomLabelProvider> {
                CustomLabelProviderImpl(get())
            }
        }
