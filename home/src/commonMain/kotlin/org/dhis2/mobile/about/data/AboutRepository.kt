package org.dhis2.mobile.about.data

import org.dhis2.mobile.about.domain.model.ServerDetails

interface AboutRepository {
    suspend fun serverDetails(): ServerDetails
}
