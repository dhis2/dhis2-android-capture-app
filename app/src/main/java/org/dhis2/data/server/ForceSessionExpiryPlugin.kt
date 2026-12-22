package org.dhis2.data.server

import io.ktor.client.call.HttpClientCall
import io.ktor.client.plugins.api.ClientPlugin
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.encodedPath
import timber.log.Timber

const val FORCED_INVALID_REFRESH_TOKEN = "forced-expiry-invalid-refresh-token"
const val FORCED_INVALID_ACCESS_TOKEN = "forced-expiry-invalid-access-token"

private const val LOG_TAG = "ForceSessionExpiry"

private const val AUTHORIZATION_HEADER = "Authorization"
private const val REFRESH_TOKEN_GRANT = "grant_type=refresh_token"
private val REFRESH_TOKEN_PARAM = Regex("(^|&)refresh_token=[^&]*")
private const val TOKEN_PATH = "token"
private const val PING_PATH = "/api/ping"
private const val MAX_BODY_LENGTH = 8 * 1024L

/**
 * Development tool that makes the current session look expired, so the app can be exercised
 * without waiting for the 30 days of inactivity it normally takes.
 *
 * It does not fake any response: it spoils what the app sends, and lets the server reject it. An
 * ordinary call loses its authorization header, so the server answers 401 and the SDK tries to
 * refresh; that refresh goes out with an invalid refresh token, so the server answers 400 and the
 * SDK discards the stored tokens and reports an expired session. From there the app behaves
 * exactly as it does after a real expiry, and the switch turns itself off so renewing the session
 * — which uses a different grant — works normally.
 *
 * The SDK installs it after its own authenticator, so it sees every request as it leaves, with the
 * authorization header already in place, including the refresh call and the retries.
 */
class ForceSessionExpiryPlugin(
    private val isArmed: () -> Boolean,
    private val disarm: () -> Unit,
) {
    val instance: ClientPlugin<Unit> =
        createClientPlugin(LOG_TAG) {
            on(Send) { request -> intercept(this, request) }
        }

    private suspend fun intercept(
        sender: Send.Sender,
        request: HttpRequestBuilder,
    ): HttpClientCall {
        val armed = isArmed()
        Timber.tag(LOG_TAG).v("armed=%s %s", armed, request.url)
        if (!armed) return sender.proceed(request)

        // Every sync starts by asking whether the server is reachable, and a spoiled answer to
        // that question stops it before anything can report an expired session
        if (request.isServerCheck()) {
            Timber.tag(LOG_TAG).d("Leaving the server check untouched")
            return sender.proceed(request)
        }

        if (!request.isTokenRequest()) {
            Timber.tag(LOG_TAG).d("Spoiling the access token of %s", request.url)
            return sender.proceed(request.withInvalidAccessToken()).also { call ->
                Timber.tag(LOG_TAG).d("%s answered %d", request.url, call.response.status.value)
            }
        }

        // The login exchange uses the same endpoint with another grant, and breaking it would
        // leave the user unable to renew the session
        val body = request.readBody()
        if (body?.contains(REFRESH_TOKEN_GRANT) != true) {
            Timber.tag(LOG_TAG).d("Leaving the login exchange untouched")
            return sender.proceed(request)
        }

        disarm()
        Timber.tag(LOG_TAG).d("Sending an invalid refresh token, the session will expire")
        return sender.proceed(request.withInvalidRefreshToken(body))
    }

    private fun HttpRequestBuilder.isServerCheck(): Boolean = url.encodedPath.endsWith(PING_PATH)

    /**
     * Recognised by the endpoint rather than by the content type of the body, which the SDK does
     * not always set on its token calls.
     */
    private fun HttpRequestBuilder.isTokenRequest(): Boolean =
        method == HttpMethod.Post && url.encodedPath.contains(TOKEN_PATH, ignoreCase = true)

    /**
     * Only bodies already held in memory are read: a streamed body could be read only once.
     */
    private fun HttpRequestBuilder.readBody(): String? =
        (body as? OutgoingContent.ByteArrayContent)
            ?.takeIf { content -> (content.contentLength ?: Long.MAX_VALUE) <= MAX_BODY_LENGTH }
            ?.bytes()
            ?.decodeToString()

    /**
     * Works on a copy, so the request the SDK holds, and may send again, keeps its own token.
     */
    private fun HttpRequestBuilder.withInvalidRefreshToken(body: String): HttpRequestBuilder {
        val spoiled =
            body.replace(REFRESH_TOKEN_PARAM) { match ->
                "${match.groupValues[1]}refresh_token=$FORCED_INVALID_REFRESH_TOKEN"
            }
        val contentType = (this.body as? OutgoingContent)?.contentType ?: ContentType.Application.FormUrlEncoded
        return HttpRequestBuilder().takeFrom(this).apply {
            setBody(TextContent(spoiled, contentType))
        }
    }

    /**
     * An invalid token is answered with a plain 401, which is what the SDK reacts to. A missing
     * header can instead be answered with a redirect to the login page, and nothing is refreshed.
     */
    private fun HttpRequestBuilder.withInvalidAccessToken(): HttpRequestBuilder =
        HttpRequestBuilder().takeFrom(this).apply {
            headers[AUTHORIZATION_HEADER] = "Bearer $FORCED_INVALID_ACCESS_TOKEN"
        }
}
