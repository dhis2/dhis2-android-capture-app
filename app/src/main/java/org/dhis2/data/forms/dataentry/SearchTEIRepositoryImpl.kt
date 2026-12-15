package org.dhis2.data.forms.dataentry

import org.dhis2.data.dhislogic.DhisEnrollmentUtils
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.organisationunit.OrganisationUnitMode

class SearchTEIRepositoryImpl(
    private val d2: D2,
    private val enrollmentUtils: DhisEnrollmentUtils,
) : SearchTEIRepository {
    override fun isUniqueTEIAttributeOnline(
        uid: String,
        value: String?,
        teiUid: String,
        programUid: String?,
    ): Boolean {
        if (value == null || programUid == null) {
            return true
        }

        val attribute =
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid(uid)
                .blockingGet()!!
        val isUnique = attribute.unique() ?: false
        val orgUnitScope = attribute.orgUnitScope() ?: false

        if (isUnique && !orgUnitScope) {
            try {
                val teiList =
                    d2
                        .trackedEntityModule()
                        .trackedEntityInstanceQuery()
                        .onlineOnly()
                        .allowOnlineCache()
                        .eq(true)
                        .byOrgUnitMode()
                        .eq(OrganisationUnitMode.ACCESSIBLE)
                        .byProgram()
                        .eq(programUid)
                        .byFilter(attribute.uid())
                        .eq(value)
                        .blockingGet()

                if (teiList.isEmpty()) {
                    return true
                }

                return teiList.none { it.uid() != teiUid }
            } catch (_: Exception) {
                // The server could not be checked: let the user save, it validates uniqueness on sync.
                return true
            }
        } else if (isUnique) {
            val orgUnit = enrollmentUtils.getOrgUnit(teiUid)

            val teiList =
                d2
                    .trackedEntityModule()
                    .trackedEntityInstanceQuery()
                    .onlineOnly()
                    .allowOnlineCache()
                    .eq(true)
                    .byProgram()
                    .eq(programUid)
                    .byFilter(attribute.uid())
                    .eq(value)
                    .byOrgUnitMode()
                    .eq(OrganisationUnitMode.DESCENDANTS)
                    .byOrgUnits()
                    .`in`(orgUnit)
                    .blockingGet()

            if (teiList.isEmpty()) {
                return true
            }

            return teiList.none { it.uid() != teiUid }
        }
        return true
    }
}
