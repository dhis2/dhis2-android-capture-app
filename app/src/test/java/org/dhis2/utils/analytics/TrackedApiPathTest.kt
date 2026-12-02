package org.dhis2.utils.analytics

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackedApiPathTest {
    @Test
    fun `drops host, context path and query string`() {
        val url =
            "https://dhis2.example.org/hmis/api/tracker/trackedEntities?filter=w75KJ2mc4zz:like:John&program=IpHINAT79UW"
                .toHttpUrl()

        assertEquals("/api/tracker/trackedEntities", url.toTrackedApiPath())
    }

    @Test
    fun `keeps only the resource name`() {
        assertEquals(
            "/api/trackedEntityInstances/*",
            "https://dhis2.example.org/api/trackedEntityInstances/PQfMcpmXeFE/enrollments".toHttpUrl().toTrackedApiPath(),
        )
        assertEquals(
            "/api/tracker/trackedEntities/*",
            "https://dhis2.example.org/api/tracker/trackedEntities/PQfMcpmXeFE".toHttpUrl().toTrackedApiPath(),
        )
        assertEquals(
            "/api/dataStore/*",
            "https://dhis2.example.org/api/dataStore/my_namespace/john.doe".toHttpUrl().toTrackedApiPath(),
        )
    }

    @Test
    fun `keeps the api version`() {
        assertEquals(
            "/api/41/expressions/*",
            "https://dhis2.example.org/api/41/expressions/description".toHttpUrl().toTrackedApiPath(),
        )
        assertEquals("/api/41/me", "https://dhis2.example.org/api/41/me".toHttpUrl().toTrackedApiPath())
    }

    @Test
    fun `hides the whole path when it has no api segment`() {
        val url = "https://dhis2.example.org/hmis/uaa/oauth/token?username=john".toHttpUrl()

        assertEquals("/*", url.toTrackedApiPath())
    }
}
