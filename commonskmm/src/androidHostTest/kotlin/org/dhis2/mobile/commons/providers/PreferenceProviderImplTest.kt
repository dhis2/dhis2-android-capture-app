package org.dhis2.mobile.commons.providers

import kotlinx.serialization.json.Json
import org.dhis2.mobile.commons.biometrics.CiphertextWrapper
import org.hisp.dhis.android.core.arch.storage.internal.SecureStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.mockito.kotlin.mock

/**
 * Pins the JSON the provider keeps in the shared preferences. The biometric credentials are the
 * critical value: if they can't be read, biometric login stops working.
 */
class PreferenceProviderImplTest {
    private val sharedPreferences = InMemorySharedPreferences()
    private val provider = PreferenceProviderImpl(sharedPreferences, mock<SecureStore>())

    @Test
    fun `reads a stored list of strings`() {
        sharedPreferences.values["key"] = """["a","b"]"""

        assertEquals(listOf("a", "b"), provider.getList("key", emptyList()))
    }

    @Test
    fun `returns the default list when nothing is stored`() {
        assertEquals(listOf("default"), provider.getList("key", listOf("default")))
    }

    @Test
    fun `stores biometric credentials as arrays of signed bytes`() {
        provider.saveBiometricCredentials(CIPHERTEXT_WRAPPER)

        assertJsonEquals(STORED_CREDENTIALS, sharedPreferences.values[BIOMETRIC_CREDENTIALS] as String)
    }

    @Test
    fun `reads biometric credentials stored by Gson`() {
        sharedPreferences.values[BIOMETRIC_CREDENTIALS] = STORED_CREDENTIALS

        assertEquals(CIPHERTEXT_WRAPPER, provider.getBiometricCredentials())
    }

    @Test
    fun `returns no biometric credentials when none are stored`() {
        assertNull(provider.getBiometricCredentials())
    }

    /**
     * R8 renamed the fields of [CiphertextWrapper] in release builds, so release devices hold
     * `{"a":[…],"b":[…]}`. Read here, it gives no ciphertext and must not crash.
     */
    @Test
    fun `credentials stored by an obfuscated release build give no ciphertext`() {
        sharedPreferences.values[BIOMETRIC_CREDENTIALS] = """{"a":[12,-3],"b":[1,2,3]}"""

        assertNull(provider.getBiometricCredentials()?.ciphertext)
    }

    private fun assertJsonEquals(
        expected: String,
        actual: String,
    ) {
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(actual))
    }

    private companion object {
        val CIPHERTEXT_WRAPPER =
            CiphertextWrapper(
                ciphertext = byteArrayOf(12, -3, 127, -128, 0),
                initializationVector = byteArrayOf(1, 2, 3),
            )
        const val STORED_CREDENTIALS = """{"ciphertext":[12,-3,127,-128,0],"initializationVector":[1,2,3]}"""
    }
}
