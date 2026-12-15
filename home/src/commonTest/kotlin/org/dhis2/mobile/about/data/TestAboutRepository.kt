package org.dhis2.mobile.about.data

import org.dhis2.mobile.about.domain.model.AppVersion
import org.dhis2.mobile.about.domain.model.SDKVersion
import org.dhis2.mobile.about.domain.model.ServerDetails
import org.dhis2.mobile.commons.model.internal.DomainOrgUnit

internal class TestAboutRepository(
    var details: ServerDetails = testServerDetails,
    var failure: Exception? = null,
    var orgUnits: List<DomainOrgUnit> = testOrgUnits,
    var orgUnitsFailure: Exception? = null,
) : AboutRepository {
    override suspend fun serverDetails(): ServerDetails {
        failure?.let { throw it }
        return details
    }

    override suspend fun serverOrgUnits(): List<DomainOrgUnit> {
        orgUnitsFailure?.let { throw it }
        return orgUnits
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

internal val testOrgUnits =
    listOf(
        DomainOrgUnit(
            uid = "root",
            label = "Sierra Leone",
            level = 1,
            path = "/root",
            namePath = listOf("Sierra Leone"),
        ),
        DomainOrgUnit(
            uid = "bo",
            label = "Bo",
            level = 2,
            path = "/root/bo",
            namePath = listOf("Sierra Leone", "Bo"),
        ),
        DomainOrgUnit(
            uid = "badjia",
            label = "Badjia",
            level = 3,
            path = "/root/bo/badjia",
            namePath = listOf("Sierra Leone", "Bo", "Badjia"),
        ),
    )
