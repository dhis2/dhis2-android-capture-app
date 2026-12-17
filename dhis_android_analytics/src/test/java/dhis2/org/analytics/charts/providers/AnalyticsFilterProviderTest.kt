package dhis2.org.analytics.charts.providers

import dhis2.org.analytics.charts.ui.OrgUnitFilterType
import kotlinx.serialization.json.Json
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.common.RelativePeriod
import org.hisp.dhis.android.core.datastore.KeyValuePair
import org.hisp.dhis.android.core.datastore.LocalDataStoreObjectRepository
import org.hisp.dhis.android.core.organisationunit.OrganisationUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * The filters are JSON kept in the SDK local data store, so these tests pin the values written
 * on devices and read them back from literal fixtures. They hold only enum names, strings, lists
 * and maps, so R8 does not change their format in release builds.
 *
 * The store is an in-memory map behind a deep-stubbed [D2].
 */
class AnalyticsFilterProviderTest {
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)
    private val store = mutableMapOf<String, String?>()
    private val analyticsFilterProvider = AnalyticsFilterProvider(d2)

    @Before
    fun setUp() {
        whenever(d2.dataStoreModule().localDataStore().value(any())) doAnswer { invocation ->
            repositoryFor(invocation.getArgument(0))
        }
    }

    // Visualizations: org units

    @Test
    fun `does not store anything for the NONE org unit filter`() {
        analyticsFilterProvider.addOrgUnitFilter(VISUALIZATION, null, OrgUnitFilterType.NONE, listOf(orgUnit("ou1")))

        assertEquals(emptyMap<String, String?>(), store)
    }

    @Test
    fun `stores the ALL org unit filter as the bare enum name and removes the selection`() {
        store["${VISUALIZATION}_ou"] = """["ou1"]"""

        analyticsFilterProvider.addOrgUnitFilter(VISUALIZATION, null, OrgUnitFilterType.ALL, emptyList())

        assertEquals(mapOf("${VISUALIZATION}_ou_type" to "ALL"), store)
    }

    @Test
    fun `stores the SELECTION org unit filter with the selected org unit uids`() {
        analyticsFilterProvider.addOrgUnitFilter(
            VISUALIZATION,
            null,
            OrgUnitFilterType.SELECTION,
            listOf(orgUnit("ou1"), orgUnit("ou2")),
        )

        assertEquals("SELECTION", store["${VISUALIZATION}_ou_type"])
        assertJsonEquals("""["ou1","ou2"]""", store["${VISUALIZATION}_ou"])
    }

    @Test
    fun `removes both org unit values of a visualization`() {
        store["${VISUALIZATION}_ou_type"] = "SELECTION"
        store["${VISUALIZATION}_ou"] = """["ou1"]"""

        analyticsFilterProvider.removeOrgUnitFilter(VISUALIZATION, null)

        assertEquals(emptyMap<String, String?>(), store)
    }

    @Test
    fun `reads the org unit filter type stored as a bare enum name`() {
        store["${VISUALIZATION}_ou_type"] = "ALL"
        assertEquals(OrgUnitFilterType.ALL, analyticsFilterProvider.visualizationOrgUnitsType(VISUALIZATION))

        store["${VISUALIZATION}_ou_type"] = "SELECTION"
        assertEquals(OrgUnitFilterType.SELECTION, analyticsFilterProvider.visualizationOrgUnitsType(VISUALIZATION))
    }

    @Test
    fun `reads the selected org units`() {
        store["${VISUALIZATION}_ou"] = """["ou1","ou2"]"""

        assertEquals(listOf("ou1", "ou2"), analyticsFilterProvider.visualizationOrgUnits(VISUALIZATION))
    }

    @Test
    fun `returns null for visualization values that are not stored`() {
        assertNull(analyticsFilterProvider.visualizationOrgUnitsType(VISUALIZATION))
        assertNull(analyticsFilterProvider.visualizationOrgUnits(VISUALIZATION))
        assertNull(analyticsFilterProvider.visualizationPeriod(VISUALIZATION))
    }

    @Test
    fun `returns null for visualization values with an unknown enum name`() {
        store["${VISUALIZATION}_ou_type"] = "UNKNOWN"
        store["${VISUALIZATION}_p"] = """["TODAY","NOT_A_PERIOD"]"""

        assertNull(analyticsFilterProvider.visualizationOrgUnitsType(VISUALIZATION))
        assertNull(analyticsFilterProvider.visualizationPeriod(VISUALIZATION))
    }

    // Visualizations: periods

    @Test
    fun `stores the period filter as a list of enum names`() {
        analyticsFilterProvider.addPeriodFilter(
            VISUALIZATION,
            null,
            listOf(RelativePeriod.TODAY, RelativePeriod.LAST_12_MONTHS),
        )

        assertJsonEquals("""["TODAY","LAST_12_MONTHS"]""", store["${VISUALIZATION}_p"])
    }

    @Test
    fun `removes the period filter of a visualization`() {
        store["${VISUALIZATION}_p"] = """["TODAY"]"""

        analyticsFilterProvider.removePeriodFilter(VISUALIZATION, null)

        assertEquals(emptyMap<String, String?>(), store)
    }

    @Test
    fun `reads the stored periods`() {
        store["${VISUALIZATION}_p"] = """["TODAY","LAST_12_MONTHS"]"""

        assertEquals(
            listOf(RelativePeriod.TODAY, RelativePeriod.LAST_12_MONTHS),
            analyticsFilterProvider.visualizationPeriod(VISUALIZATION),
        )
    }

    // Line listing columns: text filters

    @Test
    fun `stores column filters in a map keyed by the column index as a string`() {
        analyticsFilterProvider.addColumnFilter(LINE_LIST, 0, "abc")
        analyticsFilterProvider.addColumnFilter(LINE_LIST, 1, "x=y & 'z' <w>")

        assertJsonEquals("""{"0":"abc","1":"x=y & 'z' <w>"}""", store["${LINE_LIST}_c"])
    }

    @Test
    fun `rewrites the column filters without the removed column`() {
        store["${LINE_LIST}_c"] = """{"0":"abc","1":"def"}"""

        analyticsFilterProvider.removeColumnFilter(LINE_LIST, 0)

        assertJsonEquals("""{"1":"def"}""", store["${LINE_LIST}_c"])
    }

    @Test
    fun `writes an empty map when the last column filter is removed`() {
        store["${LINE_LIST}_c"] = """{"0":"abc"}"""

        analyticsFilterProvider.removeColumnFilter(LINE_LIST, 0)

        assertJsonEquals("{}", store["${LINE_LIST}_c"])
    }

    @Test
    fun `reads the column filters`() {
        store["${LINE_LIST}_c"] = """{"0":"abc","3":"def"}"""

        assertEquals(mapOf(0 to "abc", 3 to "def"), analyticsFilterProvider.trackerVisualizationFilters(LINE_LIST))
    }

    @Test
    fun `reads column filters with the characters Gson escaped`() {
        store["${LINE_LIST}_c"] = """{"1":"x\u003dy \u0026 \u0027z\u0027 \u003cw\u003e"}"""

        assertEquals(mapOf(1 to "x=y & 'z' <w>"), analyticsFilterProvider.trackerVisualizationFilters(LINE_LIST))
    }

    // Line listing columns: periods

    @Test
    fun `stores column period filters in a map keyed by the column index`() {
        analyticsFilterProvider.addPeriodFilter(LINE_LIST, 0, listOf(RelativePeriod.TODAY))
        analyticsFilterProvider.addPeriodFilter(LINE_LIST, 1, listOf(RelativePeriod.THIS_WEEK, RelativePeriod.LAST_WEEK))

        assertJsonEquals("""{"0":["TODAY"],"1":["THIS_WEEK","LAST_WEEK"]}""", store["${LINE_LIST}_p"])
    }

    @Test
    fun `rewrites the column period filters without the removed column`() {
        store["${LINE_LIST}_p"] = """{"0":["TODAY"],"1":["LAST_WEEK"]}"""

        analyticsFilterProvider.removePeriodFilter(LINE_LIST, 1)

        assertJsonEquals("""{"0":["TODAY"]}""", store["${LINE_LIST}_p"])
    }

    @Test
    fun `reads the column period filters`() {
        store["${LINE_LIST}_p"] = """{"0":["TODAY"],"2":["THIS_WEEK","LAST_WEEK"]}"""

        assertEquals(
            mapOf(
                0 to listOf(RelativePeriod.TODAY),
                2 to listOf(RelativePeriod.THIS_WEEK, RelativePeriod.LAST_WEEK),
            ),
            analyticsFilterProvider.trackerVisualizationPeriodFilters(LINE_LIST),
        )
    }

    @Test
    fun `returns null for column period filters with an unknown enum name`() {
        store["${LINE_LIST}_p"] = """{"0":["TODAY","NOT_A_PERIOD"]}"""

        assertNull(analyticsFilterProvider.trackerVisualizationPeriodFilters(LINE_LIST))
    }

    // Line listing columns: org units

    @Test
    fun `stores column org unit filters and their types in maps keyed by the column index`() {
        analyticsFilterProvider.addOrgUnitFilter(LINE_LIST, 2, OrgUnitFilterType.SELECTION, listOf(orgUnit("ou1")))
        analyticsFilterProvider.addOrgUnitFilter(LINE_LIST, 4, OrgUnitFilterType.ALL, emptyList())

        assertJsonEquals("""{"2":"SELECTION","4":"ALL"}""", store["${LINE_LIST}_ou_type"])
        assertJsonEquals("""{"2":["ou1"],"4":[]}""", store["${LINE_LIST}_ou"])
    }

    @Test
    fun `rewrites the column org unit filters without the removed column`() {
        store["${LINE_LIST}_ou_type"] = """{"2":"SELECTION","4":"ALL"}"""
        store["${LINE_LIST}_ou"] = """{"2":["ou1"],"4":[]}"""

        analyticsFilterProvider.removeOrgUnitFilter(LINE_LIST, 2)

        assertJsonEquals("""{"4":"ALL"}""", store["${LINE_LIST}_ou_type"])
        assertJsonEquals("""{"4":[]}""", store["${LINE_LIST}_ou"])
    }

    @Test
    fun `reads the column org unit filters and their types`() {
        store["${LINE_LIST}_ou_type"] = """{"2":"SELECTION","4":"ALL"}"""
        store["${LINE_LIST}_ou"] = """{"2":["ou1","ou2"],"4":[]}"""

        assertEquals(
            mapOf(2 to OrgUnitFilterType.SELECTION, 4 to OrgUnitFilterType.ALL),
            analyticsFilterProvider.trackerVisualizationOrgUnitTypeFilters(LINE_LIST),
        )
        assertEquals(
            mapOf(2 to listOf("ou1", "ou2"), 4 to emptyList()),
            analyticsFilterProvider.trackerVisualizationOrgUnitFilters(LINE_LIST),
        )
    }

    @Test
    fun `returns null for column org unit values that cannot be read`() {
        store["${LINE_LIST}_ou_type"] = "not json {"
        store["${LINE_LIST}_ou"] = "not json {"

        assertNull(analyticsFilterProvider.trackerVisualizationOrgUnitTypeFilters(LINE_LIST))
        assertNull(analyticsFilterProvider.trackerVisualizationOrgUnitFilters(LINE_LIST))
    }

    @Test
    fun `returns null for column filters that are not stored`() {
        assertNull(analyticsFilterProvider.trackerVisualizationFilters(LINE_LIST))
        assertNull(analyticsFilterProvider.trackerVisualizationPeriodFilters(LINE_LIST))
        assertNull(analyticsFilterProvider.trackerVisualizationOrgUnitTypeFilters(LINE_LIST))
        assertNull(analyticsFilterProvider.trackerVisualizationOrgUnitFilters(LINE_LIST))
    }

    private fun repositoryFor(key: String): LocalDataStoreObjectRepository {
        val repository: LocalDataStoreObjectRepository = mock()
        whenever(repository.blockingExists()) doAnswer { store.containsKey(key) }
        whenever(repository.blockingGet()) doAnswer {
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
        doAnswer { store[key] = it.getArgument(0) }.whenever(repository).blockingSet(any())
        doAnswer { store.remove(key) }.whenever(repository).blockingDeleteIfExist()
        return repository
    }

    private fun orgUnit(uid: String): OrganisationUnit = mock { on { uid() } doReturn uid }

    private fun assertJsonEquals(
        expected: String,
        actual: String?,
    ) {
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(requireNotNull(actual)))
    }

    private companion object {
        const val VISUALIZATION = "visualizationUid"
        const val LINE_LIST = "lineListUid"
    }
}
