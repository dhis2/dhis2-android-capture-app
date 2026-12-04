package org.dhis2.mobile.commons.links

import androidx.compose.ui.platform.UriHandler
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UriHandlerExtensionsTest {
    private class FakeUriHandler(
        private val failure: Exception? = null,
    ) : UriHandler {
        val openedUris = mutableListOf<String>()

        override fun openUri(uri: String) {
            failure?.let { throw it }
            openedUris += uri
        }
    }

    @Test
    fun opensTheUriAndReturnsTrue() {
        val handler = FakeUriHandler()

        val opened = handler.tryOpenUri("https://dhis2.org/android/")

        assertTrue(opened)
        assertEquals(listOf("https://dhis2.org/android/"), handler.openedUris)
    }

    @Test
    fun returnsFalseWhenNoAppCanOpenTheUri() {
        val handler = FakeUriHandler(failure = IllegalArgumentException("Can't open"))

        val opened = handler.tryOpenUri("https://dhis2.org/android/")

        assertFalse(opened)
    }
}
