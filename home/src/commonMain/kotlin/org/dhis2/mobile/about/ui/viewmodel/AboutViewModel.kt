package org.dhis2.mobile.about.ui.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.dhis2.mobile.about.domain.usecase.GetAboutDetails
import org.dhis2.mobile.about.ui.state.AboutScreenState
import org.dhis2.mobile.commons.domain.invoke
import org.dhis2.mobile.commons.extensions.launchUseCase

class AboutViewModel(
    private val getAboutDetails: GetAboutDetails,
) : ViewModel() {
    private val _aboutScreenState = MutableStateFlow(AboutScreenState())
    val aboutScreenState: StateFlow<AboutScreenState> = _aboutScreenState.asStateFlow()

    init {
        loadData()
    }

    /** Loads the details once; if loading fails they stay empty. */
    private fun loadData() =
        launchUseCase {
            getAboutDetails().onSuccess { aboutDetails ->
                _aboutScreenState.update { it.copy(serverDetails = aboutDetails) }
            }
        }
}
