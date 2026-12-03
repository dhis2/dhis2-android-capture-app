package org.dhis2.mobile.commons.links

import androidx.compose.ui.platform.UriHandler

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
    } catch (error: Exception) {
        false
    }
