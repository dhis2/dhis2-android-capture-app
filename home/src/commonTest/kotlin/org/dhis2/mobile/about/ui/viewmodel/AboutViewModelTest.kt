package org.dhis2.mobile.about.ui.viewmodel

import app.cash.turbine.test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.dhis2.mobile.about.data.FakeAboutRepository
import org.dhis2.mobile.about.data.mockServerDetails
import org.dhis2.mobile.about.data.testServerDetails
import org.dhis2.mobile.about.domain.usecase.GetAboutDetails
import org.dhis2.mobile.commons.error.DomainError
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class AboutViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private val repository = FakeAboutRepository()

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
            val viewModel = AboutViewModel(GetAboutDetails(repository))

            viewModel.aboutScreenState.test {
                assertEquals(testServerDetails, expectMostRecentItem().serverDetails)
            }
        }

    @Test
    fun keepsTheMockDetailsWhenLoadingFails() =
        runTest(testDispatcher) {
            repository.failure = DomainError.DatabaseError("error")
            val viewModel = AboutViewModel(GetAboutDetails(repository))

            viewModel.aboutScreenState.test {
                assertEquals(mockServerDetails, expectMostRecentItem().serverDetails)
            }
        }
}
