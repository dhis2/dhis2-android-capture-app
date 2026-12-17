package org.dhis2.mobile.commons.featureconfig.data

import org.dhis2.mobile.commons.featureconfig.model.Feature
import org.dhis2.mobile.commons.featureconfig.model.FeatureOptions
import org.dhis2.mobile.commons.featureconfig.model.FeatureState
import org.dhis2.mobile.commons.serialization.appJson
import org.hisp.dhis.android.core.D2
import timber.log.Timber

class FeatureConfigRepositoryImpl(
    val d2: D2,
) : FeatureConfigRepository {
    val localDataStore = d2.dataStoreModule().localDataStore()

    override val featuresList: List<FeatureState>
        get() =
            Feature.entries.map {
                val options = featureOptions(it)
                FeatureState(
                    it,
                    isFeatureEnable(it),
                    when (options) {
                        is FeatureOptions.ResponsiveHome -> options.totalItems != null
                        null -> true
                    },
                    featureOptions(it),
                )
            }

    override fun updateItem(featureState: FeatureState) {
        localDataStore
            .value(
                featureState.feature.name,
            ).blockingSet(
                featureState.enable.toString(),
            )
        localDataStore
            .value(
                "${featureState.feature.name}_extras",
            ).blockingSet(
                featureState.extras.toStoredExtras(),
            )
    }

    override fun isFeatureEnable(feature: Feature): Boolean =
        try {
            if (localDataStore.value(feature.name).blockingExists()) {
                localDataStore
                    .value(feature.name)
                    .blockingGet()
                    ?.value()
                    ?.toBooleanStrictOrNull()
                    ?: false
            } else {
                d2
                    .settingModule()
                    .generalSetting()
                    .blockingHasExperimentalFeature(feature.name) // conventions:allow no suspend: caller not suspend
            }
        } catch (e: Exception) {
            Timber.d(e.message)
            false
        }

    private fun featureOptions(feature: Feature): FeatureOptions? =
        when (feature) {
            Feature.AUTO_LOGOUT -> null
            Feature.RESPONSIVE_HOME -> FeatureOptions.ResponsiveHome(totalItems = getResponsiveHomeTotalItems())
            Feature.TWO_FACTOR_AUTHENTICATION -> null
        }

    private fun getResponsiveHomeTotalItems(): Int? {
        val value =
            localDataStore
                .value(key = "${Feature.RESPONSIVE_HOME.name}_extras")
                .blockingGet()
                ?.value()
        return value?.let {
            appJson.decodeFromString<FeatureOptions.ResponsiveHome>(it).totalItems
        }
    }

    /**
     * Each option is encoded with its own serializer, so the JSON has no `"type"` discriminator,
     * and missing options are stored as the JSON literal `null`, as Gson wrote them.
     */
    private fun FeatureOptions?.toStoredExtras(): String =
        when (this) {
            is FeatureOptions.ResponsiveHome -> appJson.encodeToString(FeatureOptions.ResponsiveHome.serializer(), this)
            null -> "null"
        }
}
