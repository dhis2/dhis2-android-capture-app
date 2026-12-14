package org.dhis2.usescases.settings.models

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class ErrorViewModel(
    @Serializable(with = SharedDateSerializer::class)
    val creationDate: Date?,
    val creationDateLabel: String?,
    val errorCode: String?,
    val errorDescription: String?,
    val errorComponent: String?,
    val isSelected: Boolean = false,
)

/** Writes dates in the format Gson used by default: the US default date-time format. */
private object SharedDateSerializer : KSerializer<Date> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("SharedDate", PrimitiveKind.STRING)

    override fun serialize(
        encoder: Encoder,
        value: Date,
    ) {
        encoder.encodeString(dateFormat().format(value))
    }

    override fun deserialize(decoder: Decoder): Date = requireNotNull(dateFormat().parse(decoder.decodeString()))

    private fun dateFormat() = DateFormat.getDateTimeInstance(DateFormat.DEFAULT, DateFormat.DEFAULT, Locale.US)
}
