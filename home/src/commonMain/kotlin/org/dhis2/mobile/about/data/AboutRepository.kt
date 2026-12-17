package org.dhis2.mobile.about.data

import org.dhis2.mobile.about.domain.model.ServerDetails
import org.dhis2.mobile.commons.model.internal.DomainOrgUnit

interface AboutRepository {
    suspend fun serverDetails(): ServerDetails

    suspend fun serverOrgUnits(): List<DomainOrgUnit>
}
