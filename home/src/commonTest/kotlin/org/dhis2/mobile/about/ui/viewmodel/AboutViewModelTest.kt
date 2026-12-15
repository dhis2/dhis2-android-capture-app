package org.dhis2.mobile.about.ui.viewmodel

import app.cash.turbine.test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.dhis2.mobile.about.data.TestAboutRepository
import org.dhis2.mobile.about.data.testOrgUnits
import org.dhis2.mobile.about.data.testServerDetails
import org.dhis2.mobile.about.domain.model.ServerDetails
import org.dhis2.mobile.about.domain.usecase.GetAboutDetails
import org.dhis2.mobile.about.domain.usecase.GetAvailableOrgUnits
import org.dhis2.mobile.commons.error.DomainError
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class AboutViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val repository = TestAboutRepository()

    private fun viewModel() =
        AboutViewModel(
            getAboutDetails = GetAboutDetails(repository),
            getAvailableOrgUnits = GetAvailableOrgUnits(repository),
        )

    private val allLabels = testOrgUnits.map { it.label }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun showsTheServerDetailsWhenTheyLoad() =
        runTest(testDispatcher) {
            val viewModel = viewModel()

            viewModel.aboutScreenState.test {
                assertEquals(testServerDetails, expectMostRecentItem().serverDetails)
            }
        }

    @Test
    fun leavesTheDetailsEmptyWhenLoadingFails() =
        runTest(testDispatcher) {
            repository.failure = DomainError.DatabaseError("error")
            val viewModel = viewModel()

            viewModel.aboutScreenState.test {
                assertEquals(ServerDetails.EMPTY, expectMostRecentItem().serverDetails)
            }
        }

    @Test
    fun orgUnitsTreeIsEmptyUntilTheyAreLoaded() =
        runTest(testDispatcher) {
            val viewModel = viewModel()

            viewModel.orgUnitsTree.test {
                assertEquals(emptyList(), expectMostRecentItem())
            }
        }

    @Test
    fun showsAllOrgUnitsWhenTheyLoad() =
        runTest(testDispatcher) {
            val viewModel = viewModel()

            viewModel.orgUnitsTree.test {
                viewModel.loadOrgUnits()

                assertEquals(allLabels, expectMostRecentItem().map { it.label })
            }
        }

    @Test
    fun filtersOrgUnitsByLabelIgnoringCase() =
        runTest(testDispatcher) {
            val viewModel = viewModel()

            viewModel.orgUnitsTree.test {
                viewModel.loadOrgUnits()
                viewModel.filterOrgUnits("bo")

                assertEquals(listOf("Bo"), expectMostRecentItem().map { it.label })
            }
        }

    @Test
    fun ignoresASearchOfOneCharacter() =
        runTest(testDispatcher) {
            val viewModel = viewModel()

            viewModel.orgUnitsTree.test {
                viewModel.loadOrgUnits()
                viewModel.filterOrgUnits("Bo")
                viewModel.filterOrgUnits("B")

                assertEquals(allLabels, expectMostRecentItem().map { it.label })
            }
        }

    @Test
    fun showsAllOrgUnitsAgainAfterClearingTheSearch() =
        runTest(testDispatcher) {
            val viewModel = viewModel()

            viewModel.orgUnitsTree.test {
                viewModel.loadOrgUnits()
                viewModel.filterOrgUnits("Bo")
                viewModel.clearSearch()

                assertEquals(allLabels, expectMostRecentItem().map { it.label })
            }
        }

    @Test
    fun leavesTheTreeEmptyWhenLoadingOrgUnitsFails() =
        runTest(testDispatcher) {
            repository.orgUnitsFailure = DomainError.DatabaseError("error")
            val viewModel = viewModel()

            viewModel.orgUnitsTree.test {
                viewModel.loadOrgUnits()

                assertEquals(emptyList(), expectMostRecentItem())
            }
            assertEquals(testServerDetails, viewModel.aboutScreenState.value.serverDetails)
        }
}
