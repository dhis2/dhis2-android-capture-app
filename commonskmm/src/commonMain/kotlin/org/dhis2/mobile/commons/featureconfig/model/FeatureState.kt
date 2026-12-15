package org.dhis2.mobile.commons.featureconfig.model

import kotlinx.serialization.Serializable

data class FeatureState(
    val feature: Feature,
    val enable: Boolean = false,
    val canBeEnabled: Boolean = true,
    val extras: FeatureOptions? = null,
)

sealed class FeatureOptions {
    @Serializable
    data class ResponsiveHome(
        val totalItems: Int?,
    ) : FeatureOptions()
}
