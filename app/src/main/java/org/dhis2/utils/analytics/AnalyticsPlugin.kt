/*
 * Copyright (c) 2004 - 2019, University of Oslo
 * All rights reserved.
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 * Redistributions of source code must retain the above copyright notice, this
 * list of conditions and the following disclaimer.
 * Redistributions in binary form must reproduce the above copyright notice,
 * this list of conditions and the following disclaimer in the documentation
 * and/or other materials provided with the distribution.
 * Neither the name of the HISP project nor the names of its contributors may
 * be used to endorse or promote products derived from this software without
 * specific prior written permission.
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON
 * ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package org.dhis2.utils.analytics

import io.ktor.client.plugins.api.ClientPlugin
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.dhis2.BuildConfig
import org.dhis2.mobile.commons.reporting.AnalyticActions
import org.dhis2.mobile.commons.reporting.trackedApiPath
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.D2Manager
import timber.log.Timber
import kotlin.coroutines.cancellation.CancellationException

/**
 * Reports to Matomo every call the server answers with an error, while a user is logged in.
 * Only the endpoint is reported: identifiers and query parameters, which can hold personal
 * data, are left out.
 *
 * The SDK installs it after its own authenticator, so it sees each request as it is sent,
 * including the retries after a token refresh.
 *
 * The event is tracked on [scope], after the call is handed back: tracking reads the database,
 * and a call made while the SDK holds a database transaction must not wait for it. Events are
 * tracked one at a time, and the ones in the queue wait without holding a thread, so a burst of
 * failed calls cannot take the io threads the SDK needs to finish that transaction.
 */
class AnalyticsPlugin(
    private val analyticHelper: AnalyticActions,
    private val scope: CoroutineScope,
    private val appVersionName: String = BuildConfig.VERSION_NAME,
    private val d2: () -> D2 = D2Manager::getD2,
) {
    private val tracking = Mutex()

    val instance: ClientPlugin<Unit> =
        createClientPlugin("Analytics") {
            on(Send) { request ->
                val call = proceed(request)
                val response = call.response

                if (response.status.value >= 400) {
                    val method = call.request.method.value
                    val path = trackedApiPath(call.request.url.segments)
                    val code = response.status.value
                    scope.launch { tracking.withLock { trackMatomoEvent(method, path, code) } }
                }
                call
            }
        }

    /**
     * Never fails the call it reports: an error here only means the event is not tracked.
     */
    private suspend fun trackMatomoEvent(
        method: String,
        path: String,
        code: Int,
    ) {
        try {
            if (!isLogged()) return
            val version = getDhis2Version() ?: return
            analyticHelper.trackMatomoEvent(
                API_CALL,
                "${method}_$path",
                "${code}_${appVersionName}_$version",
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Timber.d(error, "Could not track the failed call")
        }
    }

    private suspend fun getDhis2Version(): String? =
        d2()
            .systemInfoModule()
            .systemInfo()
            .suspendGet()
            ?.version()

    private suspend fun isLogged(): Boolean = d2().userModule().suspendIsLogged()
}
