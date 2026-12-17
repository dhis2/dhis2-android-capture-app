package org.dhis2.mobile.commons.biometrics

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Encrypted biometric credentials, stored as JSON in the shared preferences.
 *
 * Release builds up to 3.5.1 stored them with Gson after R8 had renamed the fields, as
 * `{"a":[…],"b":[…]}`. The alternative names read those credentials, so biometric login
 * keeps working after the update. Keep them: credentials are written again only when
 * biometric login is set up, so devices keep the old keys indefinitely.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CiphertextWrapper(
    @JsonNames("a") val ciphertext: ByteArray,
    @JsonNames("b") val initializationVector: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CiphertextWrapper) return false

        if (!ciphertext.contentEquals(other.ciphertext)) return false
        if (!initializationVector.contentEquals(other.initializationVector)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = ciphertext.contentHashCode()
        result = 31 * result + initializationVector.contentHashCode()
        return result
    }
}
