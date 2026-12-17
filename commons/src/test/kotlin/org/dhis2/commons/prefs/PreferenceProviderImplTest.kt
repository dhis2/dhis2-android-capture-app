package org.dhis2.commons.prefs

import kotlinx.serialization.json.Json
import org.dhis2.mobile.commons.biometrics.CiphertextWrapper
import org.dhis2.mobile.commons.providers.BIOMETRIC_CREDENTIALS
import org.hisp.dhis.android.core.arch.storage.internal.SecureStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.mockito.Mockito.RETURNS_DEEP_STUBS
import org.mockito.kotlin.mock

/** Pins the JSON the provider keeps in the shared preferences, with only its storage kept in memory. */
class PreferenceProviderImplTest {
    private val stored = mutableMapOf<String, Any?>()
    private val provider =
        object : PreferenceProviderImpl(mock(defaultAnswer = RETURNS_DEEP_STUBS), mock<SecureStore>()) {
            override fun setValue(
                key: String,
                value: Any?,
            ) {
                stored[key] = value
            }

            override fun getString(
                key: String,
                default: String?,
            ): String? = stored[key] as String? ?: default
        }

    @Test
    fun `reads a stored list of strings`() {
        stored["key"] = """["a","b"]"""

        assertEquals(listOf("a", "b"), provider.getList("key", emptyList()))
    }

    @Test
    fun `returns the default list when nothing is stored`() {
        assertEquals(listOf("default"), provider.getList("key", listOf("default")))
    }

    @Test
    fun `stores biometric credentials as arrays of signed bytes`() {
        provider.saveUserCredentialsAndCipher("serverUrl", "userName", CIPHERTEXT_WRAPPER)

        assertJsonEquals(STORED_CREDENTIALS, stored[BIOMETRIC_CREDENTIALS] as String)
    }

    @Test
    fun `reads biometric credentials stored by Gson`() {
        stored[BIOMETRIC_CREDENTIALS] = STORED_CREDENTIALS

        assertEquals(CIPHERTEXT_WRAPPER, provider.getBiometricCredentials())
    }

    @Test
    fun `returns no biometric credentials when none are stored`() {
        assertNull(provider.getBiometricCredentials())
    }

    /** Release builds hold `{"a":[…],"b":[…]}` because R8 renamed the fields. It must not crash. */
    @Test
    fun `credentials stored by an obfuscated release build give no ciphertext`() {
        stored[BIOMETRIC_CREDENTIALS] = """{"a":[12,-3],"b":[1,2,3]}"""

        assertNull(provider.getBiometricCredentials()?.ciphertext)
    }

    @Test
    fun `credentials stored by an obfuscated release build read as no credentials`() {
        stored[BIOMETRIC_CREDENTIALS] = """{"a":[12,-3],"b":[1,2,3]}"""

        assertNull(provider.getBiometricCredentials())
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
