package org.dhis2.form.data

import org.dhis2.mobile.commons.reporting.CrashReportController
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.maintenance.D2Error
import org.hisp.dhis.android.core.organisationunit.OrganisationUnitMode
import org.hisp.dhis.android.core.trackedentity.TrackedEntityAttributeValue

class UniqueAttributeController(
    private val d2: D2,
    private val crashReportController: CrashReportController,
) {
    fun checkAttributeLocal(
        orgUnitScope: Boolean,
        teiUid: String,
        attributeUid: String,
        attributeValue: String,
    ): Boolean =
        if (!orgUnitScope) {
            val hasValue =
                getTrackedEntityAttributeValues(attributeUid, attributeValue, teiUid).isNotEmpty()
            !hasValue
        } else {
            val enrollingOrgUnit = getOrgUnit(teiUid)
            val hasValue =
                getTrackedEntityAttributeValues(attributeUid, attributeValue, teiUid)
                    .map {
                        getOrgUnit(it.trackedEntityInstance())
                    }.all { it != enrollingOrgUnit }
            hasValue
        }

    fun checkAttributeOnline(
        orgUnitScope: Boolean,
        programUid: String,
        teiUid: String,
        attributeUid: String,
        attributeValue: String,
    ): Boolean {
        try {
            val teiList =
                teiCall(
                    orgUnitScope,
                    programUid,
                    teiUid,
                    attributeUid,
                    attributeValue,
                )

            if (teiList.isEmpty()) {
                return true
            }

            return teiList.none { it.uid() != teiUid }
        } catch (e: Exception) {
            trackOnlineCheckFailure(e)
            // The server could not be checked: let the user save, it validates uniqueness on sync.
            return true
        }
    }

    private fun teiCall(
        orgUnitScope: Boolean,
        programUid: String,
        teiUid: String,
        attributeUid: String,
        attributeValue: String,
    ) = if (orgUnitScope) {
        val orgUnit = getOrgUnit(teiUid)

        d2
            .trackedEntityModule()
            .trackedEntityInstanceQuery()
            .onlineOnly()
            .allowOnlineCache()
            .eq(true)
            .byProgram()
            .eq(programUid)
            .byFilter(attributeUid)
            .eq(attributeValue)
            .byOrgUnitMode()
            .eq(OrganisationUnitMode.DESCENDANTS)
            .byOrgUnits()
            .`in`(orgUnit)
            .blockingGet()
    } else {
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
            .byFilter(attributeUid)
            .eq(attributeValue)
            .blockingGet()
    }

    private fun getOrgUnit(teiUid: String): String =
        d2
            .trackedEntityModule()
            .trackedEntityInstances()
            .uid(teiUid)
            .blockingGet()
            ?.organisationUnit()
            ?: throw NoSuchElementException("Organisation unit not found for trackedEntity $teiUid")

    private fun trackOnlineCheckFailure(e: Exception) {
        val d2Error = e.cause as? D2Error
        crashReportController.addBreadCrumb(
            "SearchTEIRepositoryImpl.isUniqueAttribute",
            d2Error?.let { "component: ${it.errorComponent()}, code: ${it.errorCode()}" } ?: "No d2 Error",
        )
    }

    private fun getTrackedEntityAttributeValues(
        uid: String,
        value: String,
        teiUid: String,
    ): List<TrackedEntityAttributeValue> =
        d2
            .trackedEntityModule()
            .trackedEntityAttributeValues()
            .byTrackedEntityAttribute()
            .eq(uid)
            .byTrackedEntityInstance()
            .neq(teiUid)
            .byValue()
            .eq(value)
            .blockingGet()
}
