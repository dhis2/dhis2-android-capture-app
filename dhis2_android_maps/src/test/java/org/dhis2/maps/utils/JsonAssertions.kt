package org.dhis2.maps.utils

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals

/**
 * Compares two JSON documents by structure, ignoring whitespace and escaping differences
 * (Gson writes `&` as `&`, kotlinx.serialization does not). Key order inside an object
 * does not matter.
 */
fun assertJsonEquals(
    expected: String,
    actual: String?,
) {
    assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(requireNotNull(actual)))
}
