package org.dhis2.mobile.about.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.dhis2.mobile.about.domain.usecase.GetAboutDetails
import org.dhis2.mobile.about.ui.state.AboutScreenState
import org.dhis2.mobile.commons.domain.invoke

class AboutViewModel(
    private val getAboutDetails: GetAboutDetails,
) : ViewModel() {
    private val _aboutScreenState = MutableStateFlow(AboutScreenState())
    val aboutScreenState: StateFlow<AboutScreenState> =
        _aboutScreenState
            .onStart {
                loadData()
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(),
                AboutScreenState(),
            )

    private suspend fun loadData() {
        getAboutDetails().fold(
            onSuccess = { aboutDetails ->
                _aboutScreenState.update { it.copy(serverDetails = aboutDetails) }
            },
            onFailure = {
                // do nothing
            },
        )
    }
}
