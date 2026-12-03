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
) {
    companion object {
        /** Details with no data, shown until they load or when loading fails. */
        val EMPTY =
            ServerDetails(
                appVersion = AppVersion(versionNumber = "", commitHash = null),
                sdkVersion = SDKVersion(versionNumber = "", snapshot = null),
                build = "",
                server = "",
                user = "",
                availablePrograms = 0,
                availableDataSets = 0,
                availableOrgUnits = 0,
            )
    }
}

data class AppVersion(
    val versionNumber: String,
    val commitHash: String?,
)

data class SDKVersion(
    val versionNumber: String,
    val snapshot: String?,
)
