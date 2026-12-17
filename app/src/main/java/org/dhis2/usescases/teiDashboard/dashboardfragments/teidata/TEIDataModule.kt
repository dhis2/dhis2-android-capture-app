package org.dhis2.usescases.teiDashboard.dashboardfragments.teidata

import androidx.activity.result.ActivityResultRegistry
import dagger.Module
import dagger.Provides
import org.dhis2.commons.data.EntryMode
import org.dhis2.commons.data.ProgramConfigurationRepository
import org.dhis2.commons.date.DateUtils
import org.dhis2.commons.di.dagger.PerFragment
import org.dhis2.commons.network.NetworkUtils
import org.dhis2.commons.prefs.PreferenceProvider
import org.dhis2.commons.resources.D2ErrorUtils
import org.dhis2.commons.resources.DhisPeriodUtils
import org.dhis2.commons.resources.MetadataIconProvider
import org.dhis2.commons.resources.ResourceManager
import org.dhis2.commons.schedulers.SchedulerProvider
import org.dhis2.commons.viewmodel.DispatcherProvider
import org.dhis2.data.dhislogic.DhisEnrollmentUtils
import org.dhis2.data.forms.dataentry.SearchTEIRepository
import org.dhis2.data.forms.dataentry.SearchTEIRepositoryImpl
import org.dhis2.form.data.FormValueStore
import org.dhis2.form.data.OptionsRepository
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.commons.providers.CustomLabelProvider
import org.dhis2.mobile.commons.reporting.CrashReportController
import org.dhis2.mobileProgramRules.RuleEngineHelper
import org.dhis2.tracker.events.CreateEventUseCase
import org.dhis2.tracker.events.CreateEventUseCaseRepositoryImpl
import org.dhis2.usescases.teiDashboard.DashboardRepository
import org.dhis2.usescases.teiDashboard.dashboardfragments.teidata.teievents.ui.mapper.TEIEventCardMapper
import org.dhis2.usescases.teiDashboard.domain.GetNewEventCreationTypeOptions
import org.dhis2.usescases.teiDashboard.ui.mapper.InfoBarMapper
import org.dhis2.usescases.teiDashboard.ui.mapper.QuickActionsMapper
import org.dhis2.usescases.teiDashboard.ui.mapper.TeiDashboardCardMapper
import org.dhis2.utils.analytics.AnalyticsHelper
import org.hisp.dhis.android.core.D2
import org.koin.java.KoinJavaComponent.get

@Module
class TEIDataModule(
    private val view: TEIDataContracts.View,
    private val programUid: String?,
    private val teiUid: String,
    private val enrollmentUid: String,
    private val fragmentIsFromEventCaptureActivity: Boolean,
    private val registry: ActivityResultRegistry,
) {
    @Provides
    @PerFragment
    fun providesPresenter(
        d2: D2,
        dashboardRepository: DashboardRepository,
        teiDataRepository: TeiDataRepository,
        ruleEngineHelper: RuleEngineHelper?,
        schedulerProvider: SchedulerProvider,
        analyticsHelper: AnalyticsHelper,
        valueStore: FormValueStore,
        optionsRepository: OptionsRepository,
        getNewEventCreationTypeOptions: GetNewEventCreationTypeOptions,
        eventCreationOptionsMapper: EventCreationOptionsMapper,
        contractHandler: TeiDataContractHandler,
        dispatcherProvider: DispatcherProvider,
        createEventUseCase: CreateEventUseCase,
        d2ErrorUtils: D2ErrorUtils,
        preferences: PreferenceProvider,
    ): TEIDataPresenter =
        TEIDataPresenter(
            view = view,
            d2 = d2,
            dashboardRepository = dashboardRepository,
            teiDataRepository = teiDataRepository,
            ruleEngineHelper = ruleEngineHelper,
            programUid = programUid,
            teiUid = teiUid,
            enrollmentUid = enrollmentUid,
            fragmentIsFromEventCaptureActivity = fragmentIsFromEventCaptureActivity,
            schedulerProvider = schedulerProvider,
            analyticsHelper = analyticsHelper,
            valueStore = valueStore,
            optionsRepository = optionsRepository,
            getNewEventCreationTypeOptions = getNewEventCreationTypeOptions,
            eventCreationOptionsMapper = eventCreationOptionsMapper,
            contractHandler = contractHandler,
            dispatcher = dispatcherProvider,
            createEventUseCase = createEventUseCase,
            d2ErrorUtils = d2ErrorUtils,
            preferences = preferences,
        )

    @Provides
    @PerFragment
    fun searchTEIRepository(
        d2: D2,
        crashReportController: CrashReportController,
    ): SearchTEIRepository = SearchTEIRepositoryImpl(d2, DhisEnrollmentUtils(d2), crashReportController)

    @Provides
    @PerFragment
    fun providesRepository(
        d2: D2,
        periodUtils: DhisPeriodUtils,
        metadataIconProvider: MetadataIconProvider,
        dateUtils: DateUtils,
    ): TeiDataRepository =
        TeiDataRepositoryImpl(
            d2,
            programUid,
            teiUid,
            enrollmentUid,
            periodUtils,
            metadataIconProvider,
            dateUtils,
        )

    @Provides
    @PerFragment
    fun valueStore(
        d2: D2,
        crashReportController: CrashReportController,
        networkUtils: NetworkUtils,
        resourceManager: ResourceManager,
    ): FormValueStore =
        FormValueStore(
            d2,
            teiUid,
            EntryMode.ATTR,
            null,
            null,
            crashReportController,
            networkUtils,
            resourceManager,
        )

    @Provides
    fun provideGetNewEventCreationTypeOptions(
        programConfigurationRepository: ProgramConfigurationRepository,
    ): GetNewEventCreationTypeOptions = GetNewEventCreationTypeOptions(programConfigurationRepository)

    @Provides
    fun provideEventCreationsOptionsMapper(resourceManager: ResourceManager): EventCreationOptionsMapper =
        EventCreationOptionsMapper(resourceManager)

    @Provides
    fun provideTeiCardMapper(resourceManager: ResourceManager): TeiDashboardCardMapper = TeiDashboardCardMapper(resourceManager)

    @Provides
    fun provideInfoBarMapper(resourceManager: ResourceManager): InfoBarMapper = InfoBarMapper(resourceManager)

    @Provides
    fun provideQuickActionMapper(
        resourceManager: ResourceManager,
        customLabelProvider: CustomLabelProvider,
    ): QuickActionsMapper =
        QuickActionsMapper(
            programUid,
            resourceManager,
            customLabelProvider,
        )

    @Provides
    fun provideContractHandler() = TeiDataContractHandler(registry)

    @Provides
    @PerFragment
    fun providesTEIEventCardMapper(
        resourceManager: ResourceManager,
        dateUtils: DateUtils,
    ): TEIEventCardMapper = TEIEventCardMapper(resourceManager, dateUtils)

    @Provides
    fun provideCreateEventUseCase(repository: CreateEventUseCaseRepositoryImpl) =
        CreateEventUseCase(
            repository = repository,
        )

    @Provides
    fun provideCreateEventUseCaseRepository(
        d2: D2,
        dateUtils: DateUtils,
    ) = CreateEventUseCaseRepositoryImpl(
        d2 = d2,
        dateUtils = dateUtils,
        domainErrorMapper = get(DomainErrorMapper::class.java),
        dispatcher = get(Dispatcher::class.java),
    )

    @Provides
    fun provideD2ErrorUtils() = D2ErrorUtils(view.context, NetworkUtils(view.context))

    @Provides
    fun provideDateUtils(): DateUtils = DateUtils.getInstance()
}
