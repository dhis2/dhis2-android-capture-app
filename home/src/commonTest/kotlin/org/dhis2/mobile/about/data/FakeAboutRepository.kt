package org.dhis2.mobile.about.data

import org.dhis2.mobile.about.domain.model.AppVersion
import org.dhis2.mobile.about.domain.model.SDKVersion
import org.dhis2.mobile.about.domain.model.ServerDetails

internal class FakeAboutRepository(
    var details: ServerDetails = testServerDetails,
    var failure: Exception? = null,
) : AboutRepository {
    override suspend fun serverDetails(): ServerDetails {
        failure?.let { throw it }
        return details
    }
}

internal val testServerDetails =
    ServerDetails(
        appVersion = AppVersion(versionNumber = "3.6.0", commitHash = "abc1234"),
        sdkVersion = SDKVersion(versionNumber = "1.16.0", snapshot = null),
        build = "Standard",
        server = "https://play.dhis2.org/dev",
        user = "John Doe (admin)",
        availablePrograms = 12,
        availableDataSets = 4,
        availableOrgUnits = 7,
    )
