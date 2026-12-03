package org.dhis2.mobile.about.domain.model

data class ServerDetails(
    val appVersion: AppVersion,
    val sdkVersion: SDKVersion,
    val build: String,
    val server: String,
    val user: String,
    val availablePrograms: Int,
    val availableDataSets: Int,
    val availableOrgUnits: Int,
)

data class AppVersion(
    val versionNumber: String,
    val commitHash: String?,
)

data class SDKVersion(
    val versionNumber: String,
    val snapshot: String?,
)
