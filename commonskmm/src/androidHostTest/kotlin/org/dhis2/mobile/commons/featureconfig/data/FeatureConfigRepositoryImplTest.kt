package org.dhis2.mobile.commons.featureconfig.data

import kotlinx.serialization.json.Json
import org.dhis2.mobile.commons.featureconfig.model.Feature
import org.dhis2.mobile.commons.featureconfig.model.FeatureOptions
import org.dhis2.mobile.commons.featureconfig.model.FeatureState
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.datastore.KeyValuePair
import org.hisp.dhis.android.core.datastore.LocalDataStoreObjectRepository
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.assertEquals

/**
 * The feature states and their extras are kept in the SDK local data store. These tests pin the
 * values written and read back. The store is an in-memory map behind a deep-stubbed [D2].
 */
class FeatureConfigRepositoryImplTest {
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)
    private val store = mutableMapOf<String, String?>()
    private lateinit var repository: FeatureConfigRepositoryImpl

    @Before
    fun setUp() {
        whenever(d2.dataStoreModule().localDataStore().value(any())) doAnswer { invocation ->
            repositoryFor(invocation.getArgument(0))
        }
        repository = FeatureConfigRepositoryImpl(d2)
    }

    @Test
    fun `stores the state and the responsive home extras`() {
        repository.updateItem(
            FeatureState(Feature.RESPONSIVE_HOME, enable = true, extras = FeatureOptions.ResponsiveHome(5)),
        )

        assertEquals("true", store["RESPONSIVE_HOME"])
        assertJsonEquals("""{"totalItems":5}""", store["RESPONSIVE_HOME_extras"])
    }

    @Test
    fun `stores responsive home extras without total items as an empty object`() {
        repository.updateItem(
            FeatureState(Feature.RESPONSIVE_HOME, enable = false, extras = FeatureOptions.ResponsiveHome(null)),
        )

        assertEquals("false", store["RESPONSIVE_HOME"])
        assertJsonEquals("{}", store["RESPONSIVE_HOME_extras"])
    }

    @Test
    fun `stores missing extras as the JSON null literal`() {
        repository.updateItem(FeatureState(Feature.AUTO_LOGOUT, enable = true, extras = null))

        assertEquals("true", store["AUTO_LOGOUT"])
        assertEquals("null", store["AUTO_LOGOUT_extras"])
    }

    @Test
    fun `reads the stored total items`() {
        store["RESPONSIVE_HOME"] = "true"
        store["RESPONSIVE_HOME_extras"] = """{"totalItems":5}"""

        val responsiveHome = repository.featuresList.single { it.feature == Feature.RESPONSIVE_HOME }

        assertEquals(
            FeatureState(Feature.RESPONSIVE_HOME, enable = true, canBeEnabled = true, FeatureOptions.ResponsiveHome(5)),
            responsiveHome,
        )
    }

    @Test
    fun `reads an empty object as no total items`() {
        store["RESPONSIVE_HOME_extras"] = "{}"

        assertEquals(FeatureOptions.ResponsiveHome(null), responsiveHomeOptions())
    }

    @Test
    fun `ignores unknown keys in the stored extras`() {
        store["RESPONSIVE_HOME_extras"] = """{"totalItems":7,"addedLater":true}"""

        assertEquals(FeatureOptions.ResponsiveHome(7), responsiveHomeOptions())
    }

    /**
     * Release builds wrote the extras with Gson after R8 renamed `totalItems` to `a`. Those keys
     * are not read: the total items start empty and the next update rewrites them.
     */
    @Test
    fun `reads extras written by an obfuscated release build as no total items`() {
        store["RESPONSIVE_HOME_extras"] = """{"a":5}"""

        assertEquals(FeatureOptions.ResponsiveHome(null), responsiveHomeOptions())
    }

    @Test
    fun `reads no total items when no extras are stored`() {
        assertEquals(FeatureOptions.ResponsiveHome(null), responsiveHomeOptions())
    }

    private fun responsiveHomeOptions() = repository.featuresList.single { it.feature == Feature.RESPONSIVE_HOME }.extras

    private fun repositoryFor(key: String): LocalDataStoreObjectRepository {
        val dataStoreRepository: LocalDataStoreObjectRepository = mock()
        whenever(dataStoreRepository.blockingExists()) doAnswer { store.containsKey(key) }
        whenever(dataStoreRepository.blockingGet()) doAnswer {
            if (store.containsKey(key)) {
                KeyValuePair
                    .builder()
                    .key(key)
                    .value(store[key])
                    .build()
            } else {
                null
            }
        }
        doAnswer { store[key] = it.getArgument(0) }.whenever(dataStoreRepository).blockingSet(any())
        return dataStoreRepository
    }

    private fun assertJsonEquals(
        expected: String,
        actual: String?,
    ) {
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(requireNotNull(actual)))
    }
}
