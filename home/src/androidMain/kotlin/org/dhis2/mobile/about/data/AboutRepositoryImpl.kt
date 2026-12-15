package org.dhis2.mobile.about.data

import kotlinx.coroutines.withContext
import org.dhis2.mobile.about.domain.model.AppBuildInfo
import org.dhis2.mobile.about.domain.model.AppVersion
import org.dhis2.mobile.about.domain.model.SDKVersion
import org.dhis2.mobile.about.domain.model.ServerDetails
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.commons.error.withDomainErrors
import org.dhis2.mobile.commons.model.internal.DomainOrgUnit
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.organisationunit.OrganisationUnit
import org.hisp.dhis.android.core.user.User

internal class AboutRepositoryImpl(
    private val d2: D2,
    private val appBuildInfo: AppBuildInfo,
    private val domainErrorMapper: DomainErrorMapper,
    private val dispatcher: Dispatcher,
) : AboutRepository {
    override suspend fun serverDetails(): ServerDetails =
        withContext(dispatcher.io) {
            domainErrorMapper.withDomainErrors {
                ServerDetails(
                    appVersion =
                        AppVersion(
                            versionNumber = appBuildInfo.versionName,
                            commitHash = appBuildInfo.commitHash?.takeIf { it.isNotBlank() },
                        ),
                    sdkVersion = appBuildInfo.sdkVersion.toSdkVersion(),
                    build = appBuildInfo.build,
                    server =
                        d2
                            .systemInfoModule()
                            .systemInfo()
                            .suspendGet()
                            ?.contextPath()
                            .orEmpty(),
                    user =
                        d2
                            .userModule()
                            .user()
                            .suspendGet()
                            ?.toDisplayText()
                            .orEmpty(),
                    availablePrograms =
                        d2
                            .programModule()
                            .programs()
                            .suspendCount(),
                    availableDataSets =
                        d2
                            .dataSetModule()
                            .dataSets()
                            .suspendCount(),
                    availableOrgUnits =
                        d2
                            .organisationUnitModule()
                            .organisationUnits()
                            .byOrganisationUnitScope(OrganisationUnit.Scope.SCOPE_DATA_CAPTURE)
                            .suspendCount(),
                )
            }
        }

    /** "1.15.0-20260807.131307-73" becomes 1.15.0 with snapshot "20260807.131307-73". */
    private fun String.toSdkVersion(): SDKVersion {
        val versionNumber = substringBefore('-')
        return SDKVersion(
            versionNumber = versionNumber,
            snapshot = substringAfter('-', missingDelimiterValue = "").takeIf { it.isNotEmpty() },
        )
    }

    /** "Tracker demo User (android2)": display name, then username in brackets. */
    private fun User.toDisplayText(): String {
        val name =
            displayName?.takeIf { it.isNotBlank() }
                ?: listOfNotNull(firstName, surname).joinToString(" ").takeIf { it.isNotBlank() }
        return when {
            name != null && username != null -> "$name ($username)"
            else -> name ?: username.orEmpty()
        }
    }

    override suspend fun serverOrgUnits() =
        withContext(dispatcher.io) {
            domainErrorMapper.withDomainErrors {
                d2
                    .organisationUnitModule()
                    .organisationUnits()
                    .byOrganisationUnitScope(OrganisationUnit.Scope.SCOPE_DATA_CAPTURE)
                    .suspendGet()
                    .map { orgUnit ->
                        DomainOrgUnit(
                            uid = orgUnit.uid,
                            label = orgUnit.displayName ?: orgUnit.uid,
                            level = orgUnit.level ?: 0,
                            path = orgUnit.path ?: "",
                            namePath = orgUnit.displayNamePath,
                        )
                    }.sortedBy {
                        it.namePath.joinToString(" ")
                    }
            }
        }
}
