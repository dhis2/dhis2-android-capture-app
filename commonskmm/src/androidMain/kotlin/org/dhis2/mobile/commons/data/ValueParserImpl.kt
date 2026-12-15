package org.dhis2.mobile.commons.data

import org.dhis2.mobile.commons.resources.Res
import org.dhis2.mobile.commons.resources.no
import org.dhis2.mobile.commons.resources.yes
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.arch.helpers.GeometryHelper
import org.hisp.dhis.android.core.common.FeatureType
import org.hisp.dhis.android.core.common.Geometry
import org.hisp.dhis.android.core.maintenance.D2Error
import org.jetbrains.compose.resources.getString

internal class ValueParserImpl(
    private val d2: D2,
) : ValueParser {
    override suspend fun getValueInfo(
        uid: String,
        value: String,
    ) = getValueTypeAndOptionSetUid(uid).let { (valueType, optionSetUid) ->
        getValueInfo(valueType, optionSetUid, value)
    }

    override suspend fun valueFromMultiTextAsOptionNames(
        optionSetUid: String,
        value: String,
    ): String {
        val options =
            d2
                .optionModule()
                .options()
                .byOptionSetUid()
                .eq(optionSetUid)
                .suspendGet()
                .associate { it.code() to it.displayName() }
        return value
            .split(",")
            .map { optionCode ->
                options[optionCode]
            }.joinToString(",")
    }

    override suspend fun valueFromOptionSetAsOptionName(
        optionSetUid: String,
        value: String,
    ) = d2
        .optionModule()
        .options()
        .byOptionSetUid()
        .eq(optionSetUid)
        .byCode()
        .eq(value)
        .one()
        .suspendGet()
        ?.displayName() ?: value

    override suspend fun valueFromCoordinateAsLatLong(value: String): String {
        val geometry =
            Geometry
                .builder()
                .coordinates(value)
                .type(FeatureType.POINT)
                .build()

        // Only points have a Lat/Long label; polygons and multipolygons are shown as stored.
        return try {
            GeometryHelper.getPoint(geometry).let {
                "Lat: ${it[1]}\nLong: ${it[0]}"
            }
        } catch (_: D2Error) {
            value
        }
    }

    override suspend fun valueFromBooleanType(value: String): String =
        if (value == "true") getString(Res.string.yes) else getString(Res.string.no)

    override suspend fun valueFromTrueOnlyType(value: String): String = if (value == "true") getString(Res.string.yes) else ""

    override suspend fun valueFromOrgUnitAsOrgUnitName(value: String) =
        d2
            .organisationUnitModule()
            .organisationUnits()
            .uid(value)
            .suspendGet()
            ?.displayName() ?: value

    override suspend fun valueToFileName(value: String) =
        d2
            .fileResourceModule()
            .fileResources()
            .uid(value)
            .suspendGet()
            ?.name() ?: value

    override suspend fun valueToFilePath(value: String) =
        d2
            .fileResourceModule()
            .fileResources()
            .uid(value)
            .suspendGet()
            ?.path()

    private suspend fun getValueTypeAndOptionSetUid(uid: String) =
        trackedEntityAttribute(uid)
            ?.let { Pair(it.valueType(), it.optionSet()?.uid()) }
            ?: dataElement(uid)
                ?.let { Pair(it.valueType(), it.optionSet()?.uid()) }
            ?: Pair(null, null)

    override suspend fun valueAsOptionExists(
        optionSetUid: String,
        value: String,
    ): Boolean {
        val optionByCodeExist =
            d2
                .optionModule()
                .options()
                .byOptionSetUid()
                .eq(optionSetUid)
                .byCode()
                .eq(value)
                .one()
                .suspendExists()
        val optionByNameExist =
            d2
                .optionModule()
                .options()
                .byOptionSetUid()
                .eq(optionSetUid)
                .byDisplayName()
                .eq(value)
                .one()
                .suspendExists()
        return optionByCodeExist || optionByNameExist
    }

    private suspend fun trackedEntityAttribute(uid: String) =
        d2
            .trackedEntityModule()
            .trackedEntityAttributes()
            .uid(uid)
            .suspendGet()

    private suspend fun dataElement(uid: String) =
        d2
            .dataElementModule()
            .dataElements()
            .uid(uid)
            .suspendGet()

    override suspend fun valueAsFileExists(value: String): Boolean =
        d2
            .fileResourceModule()
            .fileResources()
            .byUid()
            .eq(value)
            .one()
            .suspendExists()

    override suspend fun valueAsOrgUnitExists(value: String): Boolean =
        d2
            .organisationUnitModule()
            .organisationUnits()
            .uid(value)
            .suspendExists()
}
