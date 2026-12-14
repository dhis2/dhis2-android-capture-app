package org.dhis2.form.data

import org.dhis2.commons.prefs.PreferenceProviderImpl
import org.hisp.dhis.android.core.arch.storage.internal.SecureStore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.RETURNS_DEEP_STUBS
import org.mockito.kotlin.mock

/**
 * The lists kept for a field are JSON in the preferences. These tests use the real provider, with
 * only its storage kept in memory, so they pin the JSON it writes and reads.
 */
class FormRepositoryPreferencesTest {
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
        FormRepositoryImpl(mock(), mock(), mock(), mock(), mock(), mock(), false, preferences, mock())

    @Test
    fun `stores a list as a JSON array of strings`() {
        repository.saveListToPreferences("uid", listOf("a", "b"))

        assertEquals("""["a","b"]""", stored["uid"])
    }

    @Test
    fun `reads a list stored with the characters Gson escaped`() {
        stored["uid"] = """["a","b \u0026 \u0027c\u0027"]"""

        assertEquals(listOf("a", "b & 'c'"), repository.getListFromPreferences("uid"))
    }

    @Test
    fun `returns an empty list when nothing is stored`() {
        assertEquals(emptyList<String>(), repository.getListFromPreferences("uid"))
    }
}
