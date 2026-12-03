package org.dhis2.mobile.about.data

import org.dhis2.mobile.about.domain.model.AppVersion
import org.dhis2.mobile.about.domain.model.SDKVersion
import org.dhis2.mobile.about.domain.model.ServerDetails

// TODO: replace with the SDK-backed implementation (one Koin binding per platform).
internal class FakeAboutRepository : AboutRepository {
    override suspend fun serverDetails(): ServerDetails = mockServerDetails // conventions:allow mock, no I/O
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
