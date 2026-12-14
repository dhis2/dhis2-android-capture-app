package org.dhis2.usescases.teiDashboard

import kotlinx.serialization.json.Json
import org.dhis2.commons.prefs.Preference
import org.dhis2.commons.prefs.PreferenceProviderImpl
import org.hisp.dhis.android.core.arch.storage.internal.SecureStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.RETURNS_DEEP_STUBS
import org.mockito.kotlin.mock

/**
 * The grouping option of every program is one JSON map in the preferences. These tests use the
 * real provider, with only its storage kept in memory, so they pin the JSON it writes and reads.
 */
class DashboardRepositoryGroupingTest {
    private val stored = mutableMapOf<String, String>()
    private val preferences =
        object : PreferenceProviderImpl(mock(defaultAnswer = RETURNS_DEEP_STUBS), mock<SecureStore>()) {
            override fun setValue(
                key: String,
                value: Any?,
            ) {
                stored[key] = value as String
            }

            override fun getString(
                key: String,
                default: String?,
            ): String? = stored[key] ?: default
        }
    private val repository =
        DashboardRepositoryImpl(
            mock(defaultAnswer = RETURNS_DEEP_STUBS),
            mock(),
            "teiUid",
            PROGRAM,
            "enrollmentUid",
            mock(),
            preferences,
            mock(),
            mock(),
            mock(),
            mock(),
        )

    @Test
    fun `groups events by default`() {
        assertTrue(repository.getGrouping())
    }

    @Test
    fun `stores the grouping option in a map keyed by program`() {
        repository.setGrouping(false)

        assertJsonEquals("""{"$PROGRAM":false}""", stored[Preference.GROUPING])
    }

    @Test
    fun `reads the grouping option of the program`() {
        stored[Preference.GROUPING] = """{"otherProgram":true,"$PROGRAM":false}"""

        assertFalse(repository.getGrouping())
    }

    @Test
    fun `keeps the grouping option of other programs`() {
        stored[Preference.GROUPING] = """{"otherProgram":false,"$PROGRAM":false}"""

        repository.setGrouping(true)

        assertJsonEquals("""{"otherProgram":false,"$PROGRAM":true}""", stored[Preference.GROUPING])
    }

    private fun assertJsonEquals(
        expected: String,
        actual: String?,
    ) {
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(requireNotNull(actual)))
    }

    private companion object {
        const val PROGRAM = "programUid"
    }
}
