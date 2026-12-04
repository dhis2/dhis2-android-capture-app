package org.dhis2.tracker.relationships.data

import kotlinx.coroutines.withContext
import org.dhis2.commons.date.toUi
import org.dhis2.commons.resources.ResourceManager
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.dhis2.mobile.commons.error.withDomainErrorsAsResult
import org.dhis2.mobile.commons.extensions.userFriendlyValue
import org.dhis2.mobile.commons.providers.CustomLabelProvider
import org.dhis2.mobile.tracker.R
import org.dhis2.mobile.tracker.resources.Res
import org.dhis2.mobile.tracker.resources.relation_creation_date_v2
import org.dhis2.mobile.tracker.resources.relationship
import org.dhis2.tracker.relationships.model.RelationshipConstraintSide
import org.dhis2.tracker.relationships.model.RelationshipModel
import org.dhis2.tracker.relationships.model.RelationshipOwnerType
import org.dhis2.tracker.relationships.model.RelationshipSection
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.common.ObjectStyle
import org.hisp.dhis.android.core.event.Event
import org.hisp.dhis.android.core.organisationunit.OrganisationUnit
import org.hisp.dhis.android.core.program.ProgramStage
import org.hisp.dhis.android.core.program.ProgramType
import org.hisp.dhis.android.core.relationship.Relationship
import org.hisp.dhis.android.core.relationship.RelationshipConstraint
import org.hisp.dhis.android.core.relationship.RelationshipConstraintType
import org.hisp.dhis.android.core.relationship.RelationshipType
import org.hisp.dhis.android.core.systeminfo.DHISVersion
import org.hisp.dhis.android.core.trackedentity.TrackedEntityInstance
import org.jetbrains.compose.resources.getString
import java.util.Date

typealias value = String
typealias label = String

abstract class RelationshipsRepository(
    private val d2: D2,
    private val resources: ResourceManager,
    private val customLabelProvider: CustomLabelProvider,
    private val programUid: String,
    private val domainErrorMapper: DomainErrorMapper,
    protected val dispatcher: Dispatcher,
) : RelationshipsRepositoryActions {
    abstract override suspend fun getRelationshipTypes(): List<RelationshipSection>

    abstract override suspend fun getRelationshipsGroupedByTypeAndSide(relationshipSection: RelationshipSection): RelationshipSection

    abstract override suspend fun getRelationships(): List<RelationshipModel>

    abstract fun createRelationship(
        selectedTeiUid: String,
        relationshipTypeUid: String,
        relationshipSide: RelationshipConstraintSide,
    ): Relationship

    protected suspend fun orgUnitInScope(orgUnitUid: String?): Boolean =
        orgUnitUid?.let {
            val inCaptureScope =
                d2
                    .organisationUnitModule()
                    .organisationUnits()
                    .byOrganisationUnitScope(OrganisationUnit.Scope.SCOPE_DATA_CAPTURE)
                    .uid(orgUnitUid)
                    .suspendExists()
            val inSearchScope =
                d2
                    .organisationUnitModule()
                    .organisationUnits()
                    .byOrganisationUnitScope(OrganisationUnit.Scope.SCOPE_TEI_SEARCH)
                    .uid(orgUnitUid)
                    .suspendExists()
            inCaptureScope || inSearchScope
        } ?: false

    protected suspend fun getTeiAttributesForRelationship(
        teiUid: String?,
        relationshipConstraint: RelationshipConstraint?,
        relationshipCreationDate: Date?,
    ): List<Pair<label, value>> {
        // Get list of ordered attributes uids
        val trackedEntityAttributesUids =
            when {
                // When there are  attributes defined in the relationship constraint
                relationshipConstraint?.trackerDataView()?.attributes()?.isNotEmpty() == true -> {
                    relationshipConstraint.trackerDataView()?.attributes()
                }

                // If not and server version is less than 38, we check the trackedEntity type attributes
                relationshipConstraint?.trackedEntityType()?.uid() != null &&
                    isServerVersionLessThan38() -> {
                    val teiTypeUid = relationshipConstraint.trackedEntityType()?.uid()
                    d2
                        .trackedEntityModule()
                        .trackedEntityTypeAttributes()
                        .byTrackedEntityTypeUid()
                        .eq(teiTypeUid)
                        .byDisplayInList()
                        .isTrue
                        .suspendGet()
                        .mapNotNull {
                            it.trackedEntityAttribute()?.uid()
                        }
                }

                else -> {
                    emptyList()
                }
            }

        // Get a list of Pair<label, value>
        val attributes =
            trackedEntityAttributesUids?.mapNotNull { attributeUid ->
                val fieldName =
                    d2
                        .trackedEntityModule()
                        .trackedEntityAttributes()
                        .uid(attributeUid)
                        .suspendGet()
                        ?.displayFormName()

                val value =
                    d2
                        .trackedEntityModule()
                        .trackedEntityAttributeValues()
                        .value(attributeUid, teiUid!!)
                        .suspendGet()
                        ?.userFriendlyValue()
                if (fieldName != null && value != null) {
                    Pair(fieldName, value)
                } else {
                    null
                }
            } ?: emptyList()

        return attributes.ifEmpty {
            val teiTypeUid = relationshipConstraint?.trackedEntityType()?.uid()
            val teiTypeName =
                d2
                    .trackedEntityModule()
                    .trackedEntityTypes()
                    .uid(teiTypeUid)
                    .suspendGet()
                    ?.name() ?: ""
            val relationshipLabel =
                customLabelProvider.getCustomRelationshipLabel(
                    programUid = programUid,
                    quantity = 1,
                )
            listOf(
                Pair(teiTypeName, ""),
                Pair(
                    getString(Res.string.relation_creation_date_v2).format(relationshipLabel),
                    relationshipCreationDate?.toUi() ?: "",
                ),
            )
        }
    }

    protected suspend fun getEventValuesForRelationship(
        eventUid: String?,
        relationshipConstraint: RelationshipConstraint?,
        relationshipCreationDate: Date?,
    ): List<Pair<label, value>> {
        // Get list of ordered data elements uids
        val dataElementUids =
            when {
                // When there are  data elements defined in the relationship constraint
                relationshipConstraint?.trackerDataView()?.dataElements()?.isNotEmpty() == true -> {
                    relationshipConstraint.trackerDataView()?.dataElements()
                }

                // If not and server version is less than 38, we check the program stage data elements
                relationshipConstraint?.programStage() != null && isServerVersionLessThan38() -> {
                    val programStageUid = relationshipConstraint.programStage()?.uid()
                    d2
                        .programModule()
                        .programStageDataElements()
                        .byProgramStage()
                        .eq(programStageUid)
                        .byDisplayInReports()
                        .isTrue
                        .suspendGetUids()
                }

                else -> {
                    emptyList()
                }
            }

        val event =
            d2
                .eventModule()
                .events()
                .withTrackedEntityDataValues()
                .uid(eventUid)
                .suspendGet()

        val dataElements =
            dataElementUids?.mapNotNull { dataElementUid ->
                val formName =
                    d2
                        .dataElementModule()
                        .dataElements()
                        .uid(dataElementUid)
                        .suspendGet()
                        ?.displayName()
                val value =
                    event
                        ?.trackedEntityDataValues()
                        ?.find { it.dataElement() == dataElementUid }
                        .userFriendlyValue()
                if (formName != null && value != null) {
                    Pair(formName, value)
                } else {
                    null
                }
            } ?: emptyList()

        return dataElements.ifEmpty {
            val relationshipLabel =
                customLabelProvider.getCustomRelationshipLabel(
                    programUid = programUid,
                    quantity = 1,
                )

            val stage =
                d2
                    .programModule()
                    .programStages()
                    .uid(event?.programStage())
                    .suspendGet()
            listOf(
                Pair(
                    stage?.displayName() ?: event?.uid() ?: "",
                    "",
                ),
                Pair(
                    getString(Res.string.relation_creation_date_v2).format(relationshipLabel),
                    relationshipCreationDate?.toUi() ?: "",
                ),
            )
        }
    }

    protected suspend fun getTeiDefaultRes(tei: TrackedEntityInstance?): Int {
        val teiType =
            d2
                .trackedEntityModule()
                .trackedEntityTypes()
                .uid(tei?.trackedEntityType())
                .suspendGet()
        return getTeiTypeDefaultRes(teiType?.uid())
    }

    private suspend fun getTeiTypeDefaultRes(teiTypeUid: String?): Int {
        val teiType =
            d2
                .trackedEntityModule()
                .trackedEntityTypes()
                .uid(teiTypeUid)
                .suspendGet()
        return resources.getObjectStyleDrawableResource(
            teiType?.style()?.icon(),
            R.drawable.photo_temp_gray,
        )
    }

    protected suspend fun getEventDefaultRes(event: Event?): Int {
        val stage =
            d2
                .programModule()
                .programStages()
                .uid(event?.programStage())
                .suspendGet()
        val program =
            d2
                .programModule()
                .programs()
                .uid(event?.program())
                .suspendGet()
        return resources.getObjectStyleDrawableResource(
            stage?.style()?.icon() ?: program?.style()?.icon(),
            R.drawable.photo_temp_gray,
        )
    }

    protected suspend fun getOwnerStyle(
        uid: String,
        relationshipOwnerType: RelationshipOwnerType,
    ): ObjectStyle? =
        when (relationshipOwnerType) {
            RelationshipOwnerType.EVENT -> {
                val event =
                    d2
                        .eventModule()
                        .events()
                        .uid(uid)
                        .suspendGet()
                val program =
                    d2
                        .programModule()
                        .programs()
                        .uid(event?.program())
                        .suspendGet()
                if (program?.programType() == ProgramType.WITHOUT_REGISTRATION) {
                    program.style()
                } else {
                    val programStage =
                        d2
                            .programModule()
                            .programStages()
                            .uid(event?.programStage())
                            .suspendGet()
                    programStage?.style()
                }
            }

            RelationshipOwnerType.TEI -> {
                val tei =
                    d2
                        .trackedEntityModule()
                        .trackedEntityInstances()
                        .uid(uid)
                        .suspendGet()
                val teType =
                    d2
                        .trackedEntityModule()
                        .trackedEntityTypes()
                        .uid(tei?.trackedEntityType())
                        .suspendGet()
                teType?.style()
            }
        }

    protected suspend fun getStage(programStageUid: String): ProgramStage? =
        d2
            .programModule()
            .programStages()
            .uid(programStageUid)
            .suspendGet()

    private fun isServerVersionLessThan38(): Boolean = !d2.systemInfoModule().versionManager().isGreaterOrEqualThan(DHISVersion.V2_38)

    override suspend fun deleteRelationship(relationshipUid: String) {
        withContext(dispatcher.io) {
            d2
                .relationshipModule()
                .relationships()
                .withItems()
                .uid(relationshipUid)
                .suspendDelete()
        }
    }

    override suspend fun addRelationship(
        selectedTeiUid: String,
        relationshipTypeUid: String,
        relationshipSide: RelationshipConstraintSide,
    ): Result<String> =
        withContext(dispatcher.io) {
            domainErrorMapper.withDomainErrorsAsResult {
                val relationship =
                    createRelationship(
                        selectedTeiUid,
                        relationshipTypeUid,
                        relationshipSide,
                    )
                val relationshipUid = d2.relationshipModule().relationships().suspendAdd(relationship)
                Result.success(relationshipUid)
            }
        }

    protected suspend fun getRelationshipTypeByUid(relationshipTypeUid: String?) =
        d2
            .relationshipModule()
            .relationshipTypes()
            .withConstraints()
            .uid(relationshipTypeUid)
            .suspendGet()

    protected suspend fun getRelationshipTitle(
        relationshipType: RelationshipType,
        entitySide: RelationshipConstraintType,
    ): String =
        when (entitySide) {
            RelationshipConstraintType.FROM -> {
                relationshipType.fromToName() ?: relationshipType.displayName()
                    ?: getString(Res.string.relationship)
            }

            RelationshipConstraintType.TO -> {
                relationshipType.toFromName() ?: relationshipType.displayName()
                    ?: getString(Res.string.relationship)
            }
        }

    override fun hasWritePermission(relationshipTypeUid: String): Boolean =
        d2
            .relationshipModule()
            .relationshipTypes()
            .withConstraints()
            .uid(relationshipTypeUid)
            .blockingGet() // conventions:allow sync caller: app's RelationshipPresenter
            ?.let { relationshipType ->
                d2.relationshipModule().relationshipService().hasAccessPermission(relationshipType)
            } ?: false
}
