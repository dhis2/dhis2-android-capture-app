package org.dhis2.usescases.settings.domain

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.dhis2.usescases.settings.models.ErrorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.text.DateFormat
import java.util.Date
import java.util.Locale

class GetSharedDataTest {
    private lateinit var getSharedData: GetSharedData

    @Before
    fun setUp() {
        getSharedData = GetSharedData()
    }

    @Test
    fun `should return json with only selected errors`() =
        runTest {
            val selectedError =
                ErrorViewModel(
                    creationDate = null,
                    creationDateLabel = "label-1",
                    errorCode = "1",
                    errorDescription = "selected error",
                    errorComponent = "component-1",
                    isSelected = true,
                )
            val unselectedError =
                ErrorViewModel(
                    creationDate = null,
                    creationDateLabel = "label-2",
                    errorCode = "2",
                    errorDescription = "unselected error",
                    errorComponent = "component-2",
                    isSelected = false,
                )

            val result = getSharedData(listOf(selectedError, unselectedError))

            assertTrue(result.isSuccess)
            assertJsonEquals(
                """[{"creationDateLabel":"label-1","errorCode":"1","errorDescription":"selected error",""" +
                    """"errorComponent":"component-1","isSelected":true}]""",
                result.getOrNull(),
            )
        }

    /** People read the shared text, nothing parses it back. The format is Gson's default for dates. */
    @Test
    fun `writes the creation date in the US default date-time format`() =
        runTest {
            val date = Date(1_700_000_000_000)
            val error =
                ErrorViewModel(
                    creationDate = date,
                    creationDateLabel = null,
                    errorCode = null,
                    errorDescription = null,
                    errorComponent = null,
                    isSelected = true,
                )

            val result = getSharedData(listOf(error))

            val expectedDate = DateFormat.getDateTimeInstance(DateFormat.DEFAULT, DateFormat.DEFAULT, Locale.US).format(date)
            assertJsonEquals("""[{"creationDate":"$expectedDate","isSelected":true}]""", result.getOrNull())
        }

    /** Gson wrote these characters as unicode escapes; the shared text now keeps them readable. */
    @Test
    fun `should write single quotes, angle brackets, ampersands and equals signs as they are`() =
        runTest {
            val error =
                ErrorViewModel(
                    creationDate = null,
                    creationDateLabel = null,
                    errorCode = null,
                    errorDescription = "Value 'a' <b> & c=d",
                    errorComponent = null,
                    isSelected = true,
                )

            val result = getSharedData(listOf(error))

            assertEquals("""[{"errorDescription":"Value 'a' <b> & c=d","isSelected":true}]""", result.getOrNull())
        }

    @Test
    fun `should return empty json array when no errors are selected`() =
        runTest {
            val unselectedError =
                ErrorViewModel(
                    creationDate = null,
                    creationDateLabel = "label",
                    errorCode = "1",
                    errorDescription = "unselected error",
                    errorComponent = "component",
                    isSelected = false,
                )

            val result = getSharedData(listOf(unselectedError))

            assertTrue(result.isSuccess)
            assertEquals("[]", result.getOrNull())
        }

    @Test
    fun `should return empty json array when input list is empty`() =
        runTest {
            val result = getSharedData(emptyList())

            assertTrue(result.isSuccess)
            assertEquals("[]", result.getOrNull())
        }

    private fun assertJsonEquals(
        expected: String,
        actual: String?,
    ) {
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(requireNotNull(actual)))
    }
}
