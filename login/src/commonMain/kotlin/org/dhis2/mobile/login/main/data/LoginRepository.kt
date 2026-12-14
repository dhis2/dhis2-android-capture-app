package org.dhis2.mobile.login.main.data

import coil3.PlatformContext
import org.dhis2.mobile.login.main.domain.model.OpenIdLoginConfiguration
import org.dhis2.mobile.login.main.domain.model.ServerValidationResult

typealias UserPassword = String

interface LoginRepository {
    suspend fun validateServer(
        server: String,
        isNetworkAvailable: Boolean,
    ): ServerValidationResult

    suspend fun loginUser(
        serverUrl: String,
        username: String,
        password: String,
    ): Result<Unit>

    suspend fun getAvailableLoginUsernames(): List<String>

    suspend fun unlockSession()

    suspend fun updateAvailableUsers(username: String)

    suspend fun updateServerUrls(serverUrl: String)

    suspend fun displayTrackingMessage(): Boolean

    /** Reports the logged-in server's version to crash reporting, if the user has consented. */
    suspend fun trackServer()

    suspend fun initialSyncDone(
        serverUrl: String,
        username: String,
    ): Boolean

    suspend fun canLoginWithBiometrics(serverUrl: String): Boolean

    suspend fun displayBiometricMessage(): Boolean

    suspend fun hasOtherAccounts(): Boolean

    suspend fun numberOfAccounts(): Int

    suspend fun updateTrackingPermissions(granted: Boolean)

    suspend fun updateBiometricsPermissions(granted: Boolean)

    context(context: PlatformContext)
    suspend fun loginWithBiometric(): Result<UserPassword>

    suspend fun deleteBiometricCredentials()

    suspend fun importDatabase(path: String): Result<Unit>

    suspend fun loginWithOpenId(openIdLoginConfiguration: OpenIdLoginConfiguration): Result<Unit>

    suspend fun getUsername(): String

    suspend fun logoutUser(): Result<Unit>

    suspend fun getDeviceEnrollmentUrl(serverUrl: String): String

    suspend fun isDeviceRegistered(): Boolean

    /**
     * Url that opens the authorization process for an already registered device. The server must
     * have been checked first, otherwise there is no stored authorization endpoint to build it.
     */
    suspend fun getAuthorizationUrl(serverUrl: String): String

    suspend fun enrollDevice(
        iat: String,
        serverURL: String,
        state: String,
    ): String

    /**
     * @param expectedUsername the account being restored, so the SDK can refuse a session that was
     * authorized by a different user. Null when the account does not exist yet.
     */
    suspend fun loginUserWithOAuth(
        serverUrl: String,
        code: String,
        state: String,
        expectedUsername: String?,
    ): Result<String?>

    suspend fun buildLogoutUrl(serverUrl: String): String

    suspend fun getServerApiVersion(serverUrl: String): String?

    suspend fun setOfflineCode(code: String): Result<Unit>

    suspend fun isUserLoggedIn(): Result<Boolean>

    suspend fun needsOfflineCode(): Result<Boolean>
}
