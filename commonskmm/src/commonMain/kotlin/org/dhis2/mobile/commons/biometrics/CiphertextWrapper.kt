package org.dhis2.mobile.commons.biometrics

import kotlinx.serialization.Serializable

@Serializable
data class CiphertextWrapper(
    val ciphertext: ByteArray,
    val initializationVector: ByteArray,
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
