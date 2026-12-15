package org.dhis2.mobile.about.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.dhis2.mobile.about.domain.usecase.GetAboutDetails
import org.dhis2.mobile.about.domain.usecase.GetAvailableOrgUnits
import org.dhis2.mobile.about.ui.state.AboutScreenState
import org.dhis2.mobile.commons.domain.invoke
import org.dhis2.mobile.commons.extensions.launchUseCase
import org.hisp.dhis.mobile.ui.designsystem.component.OrgTreeItem

class AboutViewModel(
    private val getAboutDetails: GetAboutDetails,
    private val getAvailableOrgUnits: GetAvailableOrgUnits,
) : ViewModel() {
    private val _aboutScreenState = MutableStateFlow(AboutScreenState())
    val aboutScreenState: StateFlow<AboutScreenState> = _aboutScreenState.asStateFlow()

    private val orgUnitSearch = MutableStateFlow("")

    private val _orgUnitsTree = MutableStateFlow(emptyList<OrgTreeItem>())
    val orgUnitsTree: StateFlow<List<OrgTreeItem>> =
        combine(_orgUnitsTree, orgUnitSearch) { orgTreeItems, search ->
            orgTreeItems.filter { it.label.contains(search, ignoreCase = true) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    fun loadOrgUnits() =
        launchUseCase {
            getAvailableOrgUnits().onSuccess { availableOrgUnits ->
                _orgUnitsTree.update { availableOrgUnits }
            }
        }

    fun filterOrgUnits(name: String) {
        if (name.length > 1) {
            orgUnitSearch.value = name
        } else {
            orgUnitSearch.value = ""
        }
    }

    fun clearSearch() {
        orgUnitSearch.value = ""
    }
}
