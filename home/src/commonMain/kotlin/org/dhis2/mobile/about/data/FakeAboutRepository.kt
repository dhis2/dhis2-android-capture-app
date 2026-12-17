package org.dhis2.mobile.about.data

import org.dhis2.mobile.about.domain.model.AppVersion
import org.dhis2.mobile.about.domain.model.SDKVersion
import org.dhis2.mobile.about.domain.model.ServerDetails
import org.dhis2.mobile.commons.model.internal.DomainOrgUnit

/** Sample details for platforms without the DHIS2 SDK (desktop, iOS). */
internal class FakeAboutRepository : AboutRepository {
    override suspend fun serverDetails(): ServerDetails = mockServerDetails // conventions:allow mock, no I/O

    override suspend fun serverOrgUnits(): List<DomainOrgUnit> = listOf()
}

internal val mockServerDetails =
    ServerDetails(
        appVersion =
            AppVersion(
                versionNumber = "3.5.0",
                commitHash = "b32225cee",
            ),
        sdkVersion =
            SDKVersion(
                versionNumber = "1.15.0",
                snapshot = "20260807.131307-73",
            ),
        build = "Training",
        server = "https://android.im.dhis2.org/oauth43dev",
        user = "Tracker demo User (android2)",
        availablePrograms = 6,
        availableDataSets = 3,
        availableOrgUnits = 20,
    )
