package org.dhis2.mobileProgramRules

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.dhis2.commons.rules.RuleEngineContextData
import org.hisp.dhis.android.core.program.ProgramRuleActionType
import org.hisp.dhis.rules.api.RuleEngine
import org.hisp.dhis.rules.api.RuleEngineContext
import org.hisp.dhis.rules.models.AttributeType
import org.hisp.dhis.rules.models.RuleEffect
import org.hisp.dhis.rules.models.RuleEnrollment
import org.hisp.dhis.rules.models.RuleEvent
import org.hisp.dhis.rules.models.RuleVariable
import org.hisp.dhis.rules.models.RuleVariableAttribute
import org.hisp.dhis.rules.models.RuleVariableCalculatedValue
import org.hisp.dhis.rules.models.TriggerEnvironment

/**
 * Evaluates the program rules of an event or an enrollment.
 *
 * @param includeErrorEffects when true, the effects also contain one `ERROR` effect for each rule
 * condition or rule action that failed, carrying a [org.hisp.dhis.rules.models.RuleEvaluationError].
 * Only enable it for consumers that handle those effects.
 */
class RuleEngineHelper(
    private val evaluationType: EvaluationType,
    private val rulesRepository: RulesRepository,
    private val includeErrorEffects: Boolean = false,
) {
    private val ruleEngine by lazy { RuleEngine.getInstance() }
    private lateinit var contextData: RuleEngineContextData
    private var refreshContext: Boolean = false
    private lateinit var targetEnrollment: RuleEnrollment
    private lateinit var targetEvent: RuleEvent

    fun evaluate(): List<RuleEffect> {
        var ruleEffects = emptyList<RuleEffect>()
        runBlocking {
            async { buildRuleEngineContextData(evaluationType.targetUid) }.await()
            ruleEffects =
                async {
                    when (evaluationType) {
                        is EvaluationType.Enrollment ->
                            ruleEngine.evaluate(
                                target =
                                    buildTargetEnrollment(evaluationType.targetUid).copy(
                                        attributeValues =
                                            rulesRepository.queryAttributeValues(
                                                evaluationType.targetUid,
                                            ),
                                    ),
                                ruleEvents = contextData.ruleEvents,
                                executionContext = contextData.ruleEngineContext,
                            )

                        is EvaluationType.Event ->
                            ruleEngine.evaluate(
                                target =
                                    buildTargetEvent(evaluationType.targetUid).copy(
                                        dataValues =
                                            rulesRepository.queryDataValues(
                                                evaluationType.targetUid,
                                            ),
                                    ),
                                ruleEnrollment = contextData.ruleEnrollment,
                                ruleEvents = contextData.ruleEvents,
                                executionContext = contextData.ruleEngineContext,
                            )
                    }
                }.await()
        }
        return ruleEffects.map { it.withFailedAssignTarget(contextData.ruleEngineContext.ruleVariables) }
    }

    /**
     * A failed ASSIGN to a program rule variable names the variable in `content` and has no
     * `field`. The rule engine resolves the variable's data element or attribute only when the
     * action succeeds, so resolve it here the same way: the last variable with that name, if it is
     * not a calculated value, has a field, and its type matches the evaluated target (data
     * elements for an event, attributes for an enrollment). The client can then clear that field.
     */
    private fun RuleEffect.withFailedAssignTarget(ruleVariables: List<RuleVariable>): RuleEffect {
        val failedAction = error?.failedAction
        val variableName = failedAction?.content()?.assignedVariableName()
        val variable =
            ruleVariables
                .lastOrNull { it.name == variableName }
                ?.takeIf { it !is RuleVariableCalculatedValue && it.field.isNotEmpty() }
        val attributeType =
            if (variable is RuleVariableAttribute) {
                AttributeType.TRACKED_ENTITY_ATTRIBUTE
            } else {
                AttributeType.DATA_ELEMENT
            }
        return if (
            failedAction?.type == ProgramRuleActionType.ASSIGN.name &&
            failedAction.field().isNullOrEmpty() &&
            variable != null &&
            attributeType == evaluationType.targetAttributeType()
        ) {
            copy(
                error =
                    error?.copy(
                        failedAction =
                            failedAction.copy(
                                values =
                                    failedAction.values +
                                        mapOf(FIELD_KEY to variable.field, ATTRIBUTE_TYPE_KEY to attributeType.name),
                            ),
                    ),
            )
        } else {
            this
        }
    }

    private fun EvaluationType.targetAttributeType() =
        when (this) {
            is EvaluationType.Enrollment -> AttributeType.TRACKED_ENTITY_ATTRIBUTE
            is EvaluationType.Event -> AttributeType.DATA_ELEMENT
        }

    private fun String.assignedVariableName(): String? =
        VARIABLE_PREFIXES
            .firstOrNull { startsWith(it) && endsWith(VARIABLE_SUFFIX) }
            ?.let { substring(it.length, length - VARIABLE_SUFFIX.length) }

    private suspend fun buildRuleEngineContextData(targetUid: String) {
        if (::contextData.isInitialized.not() || refreshContext) {
            val (programUid, orgUnitUid) = getProgramAndOrgUnit(targetUid)

            coroutineScope {
                val rules =
                    async {
                        rulesRepository.rules(
                            programUid = programUid,
                            eventUid = targetUid.takeIf { evaluationType !is EvaluationType.Enrollment },
                        )
                    }

                val ruleVariables = async { rulesRepository.ruleVariables(programUid = programUid) }
                val supplData = async { rulesRepository.supplementaryData(orgUnitUid = orgUnitUid) }
                val constants = async { rulesRepository.constants() }
                val ruleEnrollment = async { getRuleEnrollment(targetUid) }
                val ruleEvents = async { getRuleEvents(targetUid) }

                contextData =
                    RuleEngineContextData(
                        ruleEngineContext =
                            RuleEngineContext(
                                rules = rules.await(),
                                ruleVariables = ruleVariables.await(),
                                ruleSupplementaryData = supplData.await(),
                                constantsValues = constants.await(),
                                environment = TriggerEnvironment.ANDROIDCLIENT,
                                includeErrorEffects = includeErrorEffects,
                            ),
                        ruleEnrollment = ruleEnrollment.await(),
                        ruleEvents = ruleEvents.await(),
                    )
            }
        }
    }

    private fun getProgramAndOrgUnit(targetUid: String) =
        if (evaluationType is EvaluationType.Enrollment) {
            rulesRepository.enrollmentProgram(enrollmentUid = targetUid)
        } else {
            rulesRepository.eventProgram(eventUid = targetUid)
        }

    private suspend fun getRuleEnrollment(targetUid: String) =
        if (evaluationType !is EvaluationType.Enrollment) {
            rulesRepository.enrollment(eventUid = targetUid)
        } else {
            null
        }

    private suspend fun getRuleEvents(targetUid: String) =
        when (evaluationType) {
            is EvaluationType.Enrollment ->
                rulesRepository.enrollmentEvents(
                    enrollmentUid = targetUid,
                )

            is EvaluationType.Event ->
                rulesRepository.otherEvents(
                    eventUidToEvaluate = targetUid,
                )
        }

    private fun buildTargetEnrollment(enrollmentUid: String): RuleEnrollment {
        if (::targetEnrollment.isInitialized.not() || refreshContext) {
            targetEnrollment = rulesRepository.getRuleEnrollment(enrollmentUid)
        }

        refreshContext = false
        return targetEnrollment
    }

    private fun buildTargetEvent(eventUid: String): RuleEvent {
        if (::targetEvent.isInitialized.not() || refreshContext) {
            targetEvent = rulesRepository.getRuleEvent(eventUid)
        }

        refreshContext = false
        return targetEvent
    }

    fun refreshContext() {
        refreshContext = true
    }

    private companion object {
        const val FIELD_KEY = "field"
        const val ATTRIBUTE_TYPE_KEY = "attributeType"
        const val VARIABLE_SUFFIX = "}"
        val VARIABLE_PREFIXES = listOf("#{", "A{")
    }
}
