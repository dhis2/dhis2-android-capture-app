package org.dhis2.mobile.commons.providers

import kotlinx.serialization.json.Json
import org.dhis2.mobile.commons.biometrics.CiphertextWrapper
import org.hisp.dhis.android.core.arch.storage.internal.SecureStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    /** Release builds up to 3.5.1 stored the credentials with the field names R8 gave them. */
    @Test
    fun `reads biometric credentials stored by an obfuscated release build`() {
        sharedPreferences.values[BIOMETRIC_CREDENTIALS] = OBFUSCATED_CREDENTIALS

        assertEquals(CIPHERTEXT_WRAPPER, provider.getBiometricCredentials())
    }

    @Test
    fun `stores credentials read from an obfuscated release build with the field names`() {
        sharedPreferences.values[BIOMETRIC_CREDENTIALS] = OBFUSCATED_CREDENTIALS

        provider.saveBiometricCredentials(provider.getBiometricCredentials()!!)

        assertJsonEquals(STORED_CREDENTIALS, sharedPreferences.values[BIOMETRIC_CREDENTIALS] as String)
    }

    @Test
    fun `incomplete biometric credentials read as no credentials`() {
        sharedPreferences.values[BIOMETRIC_CREDENTIALS] = """{"a":[12,-3]}"""

        assertNull(provider.getBiometricCredentials())
    }

    /** The keys `BiometricAuthenticator` removes are the ones the login checks before offering biometrics. */
    @Test
    fun `removing the saved login leaves no saved credentials`() {
        provider.saveUserCredentials("serverUrl", "userName", null)

        SAVED_LOGIN_KEYS.forEach(provider::removeValue)

        assertFalse(provider.areCredentialsSet())
        assertFalse(provider.areSameCredentials("serverUrl", "userName"))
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
        const val OBFUSCATED_CREDENTIALS = """{"a":[12,-3,127,-128,0],"b":[1,2,3]}"""
    }
}
