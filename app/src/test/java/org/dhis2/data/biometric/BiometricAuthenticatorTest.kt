package org.dhis2.data.biometric

import org.dhis2.mobile.commons.biometrics.CiphertextWrapper
import org.dhis2.mobile.commons.providers.BIOMETRIC_CREDENTIALS
import org.dhis2.mobile.commons.providers.PreferenceProvider
import org.dhis2.mobile.commons.providers.SECURE_CREDENTIALS
import org.dhis2.mobile.commons.providers.SECURE_SERVER_URL
import org.dhis2.mobile.commons.providers.SECURE_USER_NAME
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class BiometricAuthenticatorTest {
    private val cryptographyManager: CryptographyManager = mock()
    private val preferences: PreferenceProvider = mock()
    private val authenticator = BiometricAuthenticator(mock(), cryptographyManager, preferences)

    @Test
    fun `has a protected secret when the key and its credentials are stored`() {
        whenever(cryptographyManager.isKeyReady()) doReturn true
        whenever(preferences.getBiometricCredentials()) doReturn CiphertextWrapper(byteArrayOf(1), byteArrayOf(2))

        assertTrue(authenticator.hasProtectedSecret())
        verify(cryptographyManager, never()).deleteInvalidKey()
        verify(preferences, never()).removeValue(any())
    }

    @Test
    fun `has no protected secret without a key`() {
        whenever(cryptographyManager.isKeyReady()) doReturn false

        assertFalse(authenticator.hasProtectedSecret())
        verifyNoInteractions(preferences)
    }

    /** The login offers biometrics again only when the key and every saved login value are gone. */
    @Test
    fun `forgets biometrics and the saved login when the credentials can't be read`() {
        whenever(cryptographyManager.isKeyReady()) doReturn true
        whenever(preferences.getBiometricCredentials()) doReturn null

        assertFalse(authenticator.hasProtectedSecret())
        verify(cryptographyManager).deleteInvalidKey()
        verify(preferences).removeValue(BIOMETRIC_CREDENTIALS)
        verify(preferences).removeValue(SECURE_CREDENTIALS)
        verify(preferences).removeValue(SECURE_SERVER_URL)
        verify(preferences).removeValue(SECURE_USER_NAME)
    }
}
