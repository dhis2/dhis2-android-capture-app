package org.dhis2.utils.analytics

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.commons.reporting.AnalyticActions
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.systeminfo.SystemInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

private const val API_URL = "https://test.server.org/api/me"

class AnalyticsPluginTest {
    private val analyticActions: AnalyticActions = mock()
    private val d2: D2 = mock(defaultAnswer = Mockito.RETURNS_DEEP_STUBS)

    /** Tracks on the test scope, so [advanceUntilIdle] runs what the plugin launched. */
    private fun TestScope.client(status: HttpStatusCode) =
        HttpClient(MockEngine { respond("", status) }) {
            install(
                AnalyticsPlugin(
                    analyticActions,
                    scope = this@client,
                    appVersionName = "3.6.0",
                    d2 = { d2 },
                ).instance,
            )
        }

    private suspend fun givenSession(
        logged: Boolean,
        serverVersion: String?,
    ) {
        val systemInfo: SystemInfo? = serverVersion?.let { version -> mock { on { version() } doReturn version } }
        whenever(d2.userModule().suspendIsLogged()) doReturn logged
        whenever(d2.systemInfoModule().systemInfo().suspendGet()) doReturn systemInfo
    }

    @Test
    fun `should track a call the server answers with an error`() =
        runTest {
            givenSession(logged = true, serverVersion = "2.42.1")

            client(HttpStatusCode.NotFound).get(API_URL)
            advanceUntilIdle()

            // The event names the call and carries the code and both versions
            verify(analyticActions).trackMatomoEvent(API_CALL, "GET_/api/me", "404_3.6.0_2.42.1")
        }

    @Test
    fun `should leave personal data out of the tracked call`() =
        runTest {
            givenSession(logged = true, serverVersion = "2.42.1")

            client(HttpStatusCode.Conflict).get("https://test.server.org/api/trackedEntities/aBcDeFgHiJk?filter=name:eq:Jane")
            advanceUntilIdle()

            // Neither the identifier nor the query reaches Matomo
            verify(analyticActions).trackMatomoEvent(API_CALL, "GET_/api/trackedEntities/*", "409_3.6.0_2.42.1")
        }

    @Test
    fun `should hand the call back before tracking it`() =
        runTest {
            // Tracking reads the database, which may be busy in an SDK transaction
            givenSession(logged = true, serverVersion = "2.42.1")
            val database = CompletableDeferred<Boolean>()
            whenever(d2.userModule().suspendIsLogged()) doSuspendableAnswer { database.await() }

            val response = client(HttpStatusCode.NotFound).get(API_URL)

            // The call is answered while tracking still waits
            assertEquals(HttpStatusCode.NotFound, response.status)
            verify(analyticActions, never()).trackMatomoEvent(any(), any(), any())

            // AND - the event goes out once the database answers
            database.complete(true)
            advanceUntilIdle()
            verify(analyticActions).trackMatomoEvent(API_CALL, "GET_/api/me", "404_3.6.0_2.42.1")
        }

    @Test
    fun `should track one failed call at a time`() =
        runTest {
            // The database is busy, and two calls fail meanwhile
            givenSession(logged = true, serverVersion = "2.42.1")
            val database = CompletableDeferred<Boolean>()
            whenever(d2.userModule().suspendIsLogged()) doSuspendableAnswer { database.await() }
            val client = client(HttpStatusCode.NotFound)

            client.get(API_URL)
            client.get(API_URL)
            advanceUntilIdle()

            // The second event waits for the first instead of reading the database too
            verify(d2.userModule(), times(1)).suspendIsLogged()

            // AND - both go out once the database answers
            database.complete(true)
            advanceUntilIdle()
            verify(d2.userModule(), times(2)).suspendIsLogged()
            verify(analyticActions, times(2)).trackMatomoEvent(API_CALL, "GET_/api/me", "404_3.6.0_2.42.1")
        }

    @Test
    fun `should not track a call that succeeds`() =
        runTest {
            givenSession(logged = true, serverVersion = "2.42.1")

            client(HttpStatusCode.OK).get(API_URL)
            advanceUntilIdle()

            verify(analyticActions, never()).trackMatomoEvent(any(), any(), any())
        }

    @Test
    fun `should not track errors while nobody is logged in`() =
        runTest {
            // The failed login attempts of someone who is not a user yet
            givenSession(logged = false, serverVersion = "2.42.1")

            client(HttpStatusCode.Unauthorized).get(API_URL)
            advanceUntilIdle()

            verify(analyticActions, never()).trackMatomoEvent(any(), any(), any())
        }

    @Test
    fun `should not track errors while the server version is unknown`() =
        runTest {
            // No system info has been downloaded yet
            givenSession(logged = true, serverVersion = null)

            client(HttpStatusCode.NotFound).get(API_URL)
            advanceUntilIdle()

            verify(analyticActions, never()).trackMatomoEvent(any(), any(), any())
        }

    @Test
    fun `should still return the response when tracking fails`() =
        runTest {
            // The server version cannot be read
            givenSession(logged = true, serverVersion = "2.42.1")
            whenever(d2.systemInfoModule().systemInfo().suspendGet()).thenAnswer { error("No system info") }

            val response = client(HttpStatusCode.InternalServerError).get(API_URL)
            advanceUntilIdle()

            // Analytics never breaks the call it reports on, nor the scope it tracks on
            assertEquals(HttpStatusCode.InternalServerError, response.status)
            verify(analyticActions, never()).trackMatomoEvent(any(), any(), any())
        }
}
