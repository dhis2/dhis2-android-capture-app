package org.dhis2.mobile.commons.biometrics

import kotlinx.serialization.json.Json
import org.dhis2.mobile.commons.serialization.appJson
import kotlin.test.Test
import kotlin.test.assertEquals

/** Pins the JSON keys of the stored biometric credentials, old and new. */
class CiphertextWrapperTest {
    @Test
    fun `reads the field names`() {
        assertEquals(WRAPPER, appJson.decodeFromString<CiphertextWrapper>(STORED))
    }

    /** Exact format of the release builds 3.3.1 to 3.5.1, where R8 had renamed the fields Gson wrote. */
    @Test
    fun `reads the keys of obfuscated release builds`() {
        assertEquals(WRAPPER, appJson.decodeFromString<CiphertextWrapper>(OBFUSCATED))
    }

    @Test
    fun `writes the field names instead of the obfuscated keys`() {
        assertEquals(Json.parseToJsonElement(STORED), Json.parseToJsonElement(appJson.encodeToString(WRAPPER)))
    }

    private companion object {
        val WRAPPER =
            CiphertextWrapper(
                ciphertext = byteArrayOf(12, -3, 127, -128, 0),
                initializationVector = byteArrayOf(1, 2, 3),
            )
        const val STORED = """{"ciphertext":[12,-3,127,-128,0],"initializationVector":[1,2,3]}"""
        const val OBFUSCATED = """{"a":[12,-3,127,-128,0],"b":[1,2,3]}"""
    }
}
