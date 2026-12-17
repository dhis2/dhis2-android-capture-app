package org.dhis2.mobile.commons.reporting

import kotlin.test.Test
import kotlin.test.assertEquals

class TrackedApiPathTest {
    @Test
    fun `GIVEN a context path WHEN tracked THEN it is dropped`() {
        assertEquals(
            "/api/tracker/trackedEntities",
            trackedApiPath(listOf("hmis", "api", "tracker", "trackedEntities")),
        )
    }

    @Test
    fun `GIVEN segments after the resource WHEN tracked THEN only the resource name is kept`() {
        assertEquals(
            "/api/trackedEntityInstances/*",
            trackedApiPath(listOf("api", "trackedEntityInstances", "PQfMcpmXeFE", "enrollments")),
        )
        assertEquals(
            "/api/tracker/trackedEntities/*",
            trackedApiPath(listOf("api", "tracker", "trackedEntities", "PQfMcpmXeFE")),
        )
        assertEquals(
            "/api/dataStore/*",
            trackedApiPath(listOf("api", "dataStore", "my_namespace", "john.doe")),
        )
    }

    @Test
    fun `GIVEN an api version WHEN tracked THEN it is kept`() {
        assertEquals("/api/41/expressions/*", trackedApiPath(listOf("api", "41", "expressions", "description")))
        assertEquals("/api/41/me", trackedApiPath(listOf("api", "41", "me")))
    }

    @Test
    fun `GIVEN a trailing slash WHEN tracked THEN the empty segment is ignored`() {
        assertEquals("/api/me", trackedApiPath(listOf("api", "me", "")))
    }

    @Test
    fun `GIVEN a path without an api segment WHEN tracked THEN the whole path is hidden`() {
        assertEquals("/*", trackedApiPath(listOf("hmis", "uaa", "oauth", "token")))
    }
}
