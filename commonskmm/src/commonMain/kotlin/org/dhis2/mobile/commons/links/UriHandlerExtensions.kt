package org.dhis2.mobile.commons.links

import androidx.compose.ui.platform.UriHandler
import kotlin.coroutines.cancellation.CancellationException

/**
 * Opens [uri] in an external app, usually the browser.
 *
 * @return false when no app could open it (for example, no browser on Android), instead of
 * throwing like [UriHandler.openUri].
 */
fun UriHandler.tryOpenUri(uri: String): Boolean =
    try {
        openUri(uri)
        true
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        false
    }
