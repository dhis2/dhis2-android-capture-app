package org.dhis2.maps.model

import kotlinx.serialization.Serializable
import org.hisp.dhis.mobile.ui.designsystem.component.model.LocationItemModel

/**
 * The stored format of a [LocationItemModel.StoredResult]. Gson wrote every field of the design
 * system class, its own `stored*` fields and the inherited display fields, so both sets are kept.
 */
@Serializable
internal data class StoredLocationDto(
    val storedTitle: String,
    val storedSubtitle: String,
    val storedLatitude: Double,
    val storedLongitude: Double,
    val title: String? = null,
    val subtitle: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
)

internal fun StoredLocationDto.toStoredResult() =
    LocationItemModel.StoredResult(
        storedTitle = storedTitle,
        storedSubtitle = storedSubtitle,
        storedLatitude = storedLatitude,
        storedLongitude = storedLongitude,
    )

internal fun LocationItemModel.StoredResult.toStoredLocationDto() =
    StoredLocationDto(
        storedTitle = title,
        storedSubtitle = subtitle,
        storedLatitude = latitude,
        storedLongitude = longitude,
        title = title,
        subtitle = subtitle,
        latitude = latitude,
        longitude = longitude,
    )
