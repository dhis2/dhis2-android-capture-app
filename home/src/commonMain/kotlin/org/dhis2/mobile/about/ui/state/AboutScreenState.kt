package org.dhis2.mobile.about.ui.state

import org.dhis2.mobile.about.domain.model.ServerDetails

data class AboutScreenState(
    val serverDetails: ServerDetails = ServerDetails.EMPTY,
)
