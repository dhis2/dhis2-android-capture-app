package org.dhis2.maps.usecases

import kotlinx.coroutines.test.runTest
import org.dhis2.maps.utils.assertJsonEquals
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.datastore.KeyValuePair
import org.hisp.dhis.mobile.ui.designsystem.component.model.LocationItemModel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * The stored locations are JSON kept in the SDK local data store. These tests pin the format with
 * readable keys, which unit tests and debug builds write, and check that the obfuscated format
 * release builds wrote with Gson is dropped instead of crashing.
 *
 * They also pin a current quirk: [SearchLocationManager.storeLocation] starts from
 * [SearchLocationManager.getAvailableLocations], which returns the list reversed, so every store
 * writes the existing entries in reverse order, and trimming removes the first entry of that
 * reversed list. Fixing it is out of scope for the Gson migration.
 */
class SearchLocationManagerTest {
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)
    private val storedLocation get() = d2.dataStoreModule().localDataStore().value(STORED_LOCATION)

    private fun givenStoredValue(json: String?) {
        val keyValuePair = json?.let { value -> mock<KeyValuePair> { on { value() } doReturn value } }
        whenever(storedLocation.blockingGet()) doReturn keyValuePair
    }

    private fun writtenValue(): String {
        val captor = argumentCaptor<String>()
        verify(storedLocation).blockingSet(captor.capture())
        return captor.firstValue
    }

    @Test
    fun `stores the first location with stored and display fields`() =
        runTest {
            givenStoredValue(null)

            SearchLocationManager(d2).storeLocation(
                LocationItemModel.SearchResult("Rock & Roll's Café", "Oslo", 59.91, 10.75),
            )

            assertJsonEquals(
                """
                [{"storedTitle":"Rock & Roll's Café","storedSubtitle":"Oslo","storedLatitude":59.91,"storedLongitude":10.75,
                  "title":"Rock & Roll's Café","subtitle":"Oslo","latitude":59.91,"longitude":10.75}]
                """,
                writtenValue(),
            )
        }

    @Test
    fun `reads locations written by the current version, newest first`() =
        runTest {
            givenStoredValue(STORED_TWO_LOCATIONS)

            val locations = SearchLocationManager(d2).getAvailableLocations()

            assertEquals(listOf("Second", "First"), locations.map { it.title })
            assertEquals(listOf("B", "A"), locations.map { it.subtitle })
            assertEquals(listOf(2.0, 1.0), locations.map { it.latitude })
            assertEquals(listOf(-2.5, 1.0E-5), locations.map { it.longitude })
        }

    @Test
    fun `ignores unknown keys in stored locations`() =
        runTest {
            givenStoredValue(
                """[{"storedTitle":"First","storedSubtitle":"A","storedLatitude":1.0,"storedLongitude":1.0,
                    "title":"First","subtitle":"A","latitude":1.0,"longitude":1.0,"addedLater":true}]""",
            )

            val locations = SearchLocationManager(d2).getAvailableLocations()

            assertEquals(listOf("First"), locations.map { it.title })
        }

    @Test
    fun `starts with an empty history when the stored value was written by an obfuscated release build`() =
        runTest {
            givenStoredValue(STORED_BY_RELEASE_BUILD)

            val locations = SearchLocationManager(d2).getAvailableLocations()

            assertEquals(emptyList<LocationItemModel.StoredResult>(), locations)
        }

    @Test
    fun `replaces an unreadable stored value with the new location`() =
        runTest {
            givenStoredValue(STORED_BY_RELEASE_BUILD)

            SearchLocationManager(d2).storeLocation(LocationItemModel.SearchResult("Third", "C", 3.0, 3.0))

            assertJsonEquals("[$THIRD]", writtenValue())
        }

    @Test
    fun `appends a new location after the stored ones written in reverse order`() =
        runTest {
            givenStoredValue(STORED_TWO_LOCATIONS)

            SearchLocationManager(d2).storeLocation(LocationItemModel.SearchResult("Third", "C", 3.0, 3.0))

            assertJsonEquals("[$SECOND,$FIRST,$THIRD]", writtenValue())
        }

    @Test
    fun `does not store a location with the same coordinates twice`() =
        runTest {
            givenStoredValue(STORED_TWO_LOCATIONS)

            SearchLocationManager(d2).storeLocation(LocationItemModel.SearchResult("Other name", "Z", 2.0, -2.5))

            assertJsonEquals("[$SECOND,$FIRST]", writtenValue())
        }

    @Test
    fun `drops the first entry of the reversed list when the maximum is reached`() =
        runTest {
            givenStoredValue(STORED_TWO_LOCATIONS)

            SearchLocationManager(d2, maxStoredLocations = 2).storeLocation(
                LocationItemModel.SearchResult("Third", "C", 3.0, 3.0),
            )

            assertJsonEquals("[$FIRST,$THIRD]", writtenValue())
        }

    private companion object {
        const val FIRST =
            """{"storedTitle":"First","storedSubtitle":"A","storedLatitude":1.0,"storedLongitude":1.0E-5,""" +
                """"title":"First","subtitle":"A","latitude":1.0,"longitude":1.0E-5}"""
        const val SECOND =
            """{"storedTitle":"Second","storedSubtitle":"B","storedLatitude":2.0,"storedLongitude":-2.5,""" +
                """"title":"Second","subtitle":"B","latitude":2.0,"longitude":-2.5}"""
        const val THIRD =
            """{"storedTitle":"Third","storedSubtitle":"C","storedLatitude":3.0,"storedLongitude":3.0,""" +
                """"title":"Third","subtitle":"C","latitude":3.0,"longitude":3.0}"""

        /** Two locations as the current version writes them. */
        const val STORED_TWO_LOCATIONS = "[$FIRST,$SECOND]"

        /**
         * A location as a release build wrote it with Gson: R8 renames the design system fields,
         * so the keys come from the release mapping instead of the property names.
         */
        const val STORED_BY_RELEASE_BUILD =
            """[{"e":"First","f":"A","g":1.0,"h":1.0,"a":"First","b":"A","c":1.0,"d":1.0}]"""
    }
}
