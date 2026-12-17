package org.dhis2.data.server

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.contentType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FORM = "application/x-www-form-urlencoded"
private const val TOKEN_URL = "https://test.server.org/oauth2/token"
private const val API_URL = "https://test.server.org/api/me"

private typealias Request = HttpRequestBuilder.() -> Unit

class ForceSessionExpiryPluginTest {
    private val sent = mutableListOf<HttpRequestData>()
    private var armed = true
    private var disarmed = false

    private val plugin =
        ForceSessionExpiryPlugin(
            isArmed = { armed },
            disarm = { disarmed = true },
        )

    @Test
    fun `should leave requests untouched when the switch is off`() {
        // GIVEN
        armed = false
        val request = apiRequest()

        // WHEN
        val proceeded = proceed(request)

        // THEN - the dev tool is inert unless somebody turns it on
        assertEquals("Bearer token", proceeded.header("Authorization"))
    }

    @Test
    fun `should spoil the access token so the server rejects the call`() {
        // GIVEN - an ordinary api call with a still valid access token
        val request = apiRequest()

        // WHEN
        val proceeded = proceed(request)

        // THEN - an invalid token earns a clean 401, which is what makes the SDK try to refresh.
        // Removing the header instead can be answered with a redirect, which refreshes nothing
        assertEquals("Bearer $FORCED_INVALID_ACCESS_TOKEN", proceeded.header("Authorization"))
    }

    @Test
    fun `should leave the server check alone`() {
        // GIVEN - the ping every sync starts with, to decide whether the server is reachable
        val request: Request = {
            url("http://test.server.org/api/ping")
            header("Authorization", "Bearer token")
        }

        // WHEN
        val proceeded = proceed(request)

        // THEN - spoiling it makes the sync give up as "server not available" before reaching
        // anything that could report an expired session
        assertEquals("Bearer token", proceeded.header("Authorization"))
    }

    @Test
    fun `should spoil the refresh token so the server rejects the refresh`() {
        // GIVEN - the refresh the SDK sends after that 401
        val request = tokenRequest("grant_type=refresh_token&refresh_token=real-token&client_id=abc")

        // WHEN
        val proceeded = proceed(request)

        // THEN - the server answers 400, the SDK discards the tokens and reports an expired
        // session, exactly as it does after 30 days of inactivity
        val body = proceeded.bodyAsString()
        assertTrue(body.contains("grant_type=refresh_token"))
        assertTrue(body.contains("refresh_token=$FORCED_INVALID_REFRESH_TOKEN"))
        assertTrue(!body.contains("real-token"))

        // AND - it disarms itself, so renewing the session afterwards works normally
        assertTrue(disarmed)
    }

    @Test
    fun `should leave the login exchange alone`() {
        // GIVEN - the authorization code exchange of a login, which uses the same endpoint
        val request = tokenRequest("grant_type=authorization_code&code=abc&client_id=abc")

        // WHEN
        val proceeded = proceed(request)

        // THEN - breaking this would stop the user from ever renewing the session
        assertEquals(
            "grant_type=authorization_code&code=abc&client_id=abc",
            proceeded.bodyAsString(),
        )
        assertTrue(!disarmed)
    }

    private fun apiRequest(): Request =
        {
            url(API_URL)
            header("Authorization", "Bearer token")
        }

    /** Built the way the SDK builds its token calls: a form encoded text body. */
    private fun tokenRequest(body: String): Request =
        {
            method = HttpMethod.Post
            url(TOKEN_URL)
            contentType(ContentType.parse(FORM))
            setBody(body)
        }

    private fun proceed(request: Request): HttpRequestData {
        val client =
            HttpClient(
                MockEngine { sentRequest ->
                    sent += sentRequest
                    respond("", HttpStatusCode.OK)
                },
            ) { install(plugin.instance) }

        runTest { client.request(request) }

        return sent.single()
    }

    private fun HttpRequestData.header(name: String): String? = headers[name]

    private fun HttpRequestData.bodyAsString(): String = (body as OutgoingContent.ByteArrayContent).bytes().decodeToString()

    @Test
    fun `should spoil a refresh whose body carries no content type`() {
        // GIVEN - a refresh sent as raw bytes, with no form content type of its own
        val request: Request = {
            method = HttpMethod.Post
            url(TOKEN_URL)
            setBody("grant_type=refresh_token&refresh_token=real-token".toByteArray())
        }

        // WHEN
        val proceeded = proceed(request)

        // THEN - the refresh is still recognised, otherwise it would succeed and nothing would
        // ever look expired
        assertTrue(proceeded.bodyAsString().contains("refresh_token=$FORCED_INVALID_REFRESH_TOKEN"))
        assertTrue(disarmed)
    }

    @Test
    fun `should not read the body of requests that are not token calls`() {
        // GIVEN - an upload, whose body may be large and readable only once
        val request: Request = {
            method = HttpMethod.Post
            url("https://test.server.org/api/tracker")
            header("Authorization", "Bearer token")
            contentType(ContentType.Application.Json)
            setBody("{\"events\":[]}")
        }

        // WHEN
        val proceeded = proceed(request)

        // THEN - only the header is touched, the body travels as it was
        assertEquals("Bearer $FORCED_INVALID_ACCESS_TOKEN", proceeded.header("Authorization"))
        assertEquals("{\"events\":[]}", proceeded.bodyAsString())
    }
}
