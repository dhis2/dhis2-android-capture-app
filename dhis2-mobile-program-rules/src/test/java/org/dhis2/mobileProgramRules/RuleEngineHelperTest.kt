package org.dhis2.mobileProgramRules

import kotlinx.coroutines.test.runTest
import org.dhis2.mobileProgramRules.RuleConstants.LEGENDSET_LABEL
import org.hisp.dhis.android.core.program.ProgramRuleActionType
import org.hisp.dhis.rules.api.RuleSupplementaryData
import org.hisp.dhis.rules.models.AttributeType
import org.hisp.dhis.rules.models.Rule
import org.hisp.dhis.rules.models.RuleAction
import org.hisp.dhis.rules.models.RuleEnrollment
import org.hisp.dhis.rules.models.RuleEnrollmentStatus
import org.hisp.dhis.rules.models.RuleErrorKind
import org.hisp.dhis.rules.models.RuleErrorSource
import org.hisp.dhis.rules.models.RuleValueType
import org.hisp.dhis.rules.models.RuleVariable
import org.hisp.dhis.rules.models.RuleVariableAttribute
import org.hisp.dhis.rules.models.RuleVariableCalculatedValue
import org.hisp.dhis.rules.models.RuleVariableCurrentEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.Date

class RuleEngineHelperTest {
    private val rulesRepository: RulesRepository = mock()

    private fun createFeedbackRule(
        data: String,
        actionType: String,
        priority: Int?,
        values: Map<String, String> = emptyMap(),
    ): Rule =
        Rule(
            condition = "true",
            actions =
                listOf(
                    RuleAction(data = "'$data'", type = actionType, values = values),
                ),
            uid = data,
            name = "Rule 1",
            programStage = null,
            priority = priority,
        )

    private fun createEnrollment(): RuleEnrollment =
        RuleEnrollment(
            "test_enrollment",
            "test_program",
            Date().toRuleEngineLocalDate(),
            Date().toRuleEngineLocalDate(),
            RuleEnrollmentStatus.ACTIVE,
            "test_ou",
            "test_ou_code",
            emptyList(),
        )

    @Test
    fun `Should return effects order by priority`() =
        runTest {
            val rules =
                listOf(
                    createFeedbackRule(
                        data = "Rule1",
                        actionType = ProgramRuleActionType.DISPLAYKEYVALUEPAIR.name,
                        priority = 1,
                    ),
                    createFeedbackRule(
                        data = "Rule2",
                        actionType = ProgramRuleActionType.DISPLAYTEXT.name,
                        priority = 3,
                    ),
                    createFeedbackRule(
                        data = "Rule3",
                        actionType = ProgramRuleActionType.DISPLAYKEYVALUEPAIR.name,
                        priority = null,
                    ),
                    createFeedbackRule(
                        data = "Rule4",
                        actionType = ProgramRuleActionType.DISPLAYKEYVALUEPAIR.name,
                        priority = 2,
                    ),
                )

            whenever(rulesRepository.rules(any(), anyOrNull())) doReturn rules
            whenever(rulesRepository.ruleVariables(any())) doReturn emptyList()
            whenever(rulesRepository.supplementaryData(any())) doReturn RuleSupplementaryData()
            whenever(rulesRepository.constants()) doReturn emptyMap()
            whenever(rulesRepository.enrollmentEvents(any())) doReturn emptyList()
            whenever(rulesRepository.getRuleEnrollment(any())) doReturn createEnrollment()
            whenever(rulesRepository.queryAttributeValues(any())) doReturn emptyList()
            whenever(rulesRepository.enrollmentProgram(any())) doReturn Pair("program", "orgunit")

            val engineHelper =
                RuleEngineHelper(EvaluationType.Enrollment("enrollment"), rulesRepository)

            val ruleEffects = engineHelper.evaluate()

            assertEquals(
                ruleEffects.map { it.data },
                listOf("Rule1", "Rule4", "Rule2", "Rule3"),
            )
        }

    @Test
    fun `Should return values passed to ruleActions`() =
        runTest {
            val rules =
                listOf(
                    createFeedbackRule(
                        data = "Rule1",
                        actionType = ProgramRuleActionType.DISPLAYKEYVALUEPAIR.name,
                        priority = 1,
                        values = mapOf(LEGENDSET_LABEL to "test_legend_set"),
                    ),
                )

            whenever(rulesRepository.rules(any(), anyOrNull())) doReturn rules
            whenever(rulesRepository.ruleVariables(any())) doReturn emptyList()
            whenever(rulesRepository.supplementaryData(any())) doReturn RuleSupplementaryData()
            whenever(rulesRepository.constants()) doReturn emptyMap()
            whenever(rulesRepository.enrollmentEvents(any())) doReturn emptyList()
            whenever(rulesRepository.getRuleEnrollment(any())) doReturn createEnrollment()
            whenever(rulesRepository.queryAttributeValues(any())) doReturn emptyList()
            whenever(rulesRepository.enrollmentProgram(any())) doReturn Pair("program", "orgunit")

            val engineHelper =
                RuleEngineHelper(EvaluationType.Enrollment("enrollment"), rulesRepository)

            val ruleEffects = engineHelper.evaluate()

            assertEquals(ruleEffects.size, 1)
            assertEquals(ruleEffects.first().ruleAction.values, mapOf(LEGENDSET_LABEL to "test_legend_set"))
        }

    @Test
    fun `Should return a structured error effect when an ASSIGN action fails and errors are included`() =
        runTest {
            mockEnrollmentContext(listOf(failingZScoreAssignRule()))

            val ruleEffects =
                RuleEngineHelper(
                    EvaluationType.Enrollment("enrollment"),
                    rulesRepository,
                    includeErrorEffects = true,
                ).evaluate()

            val error = ruleEffects.single().error!!
            assertEquals(RuleErrorSource.ACTION, error.source)
            assertEquals(RuleErrorKind.INVALID_ARGUMENT, error.kind)
            assertEquals(ProgramRuleActionType.ASSIGN.name, error.failedAction?.type)
            assertEquals("waz", error.failedAction?.field())
        }

    @Test
    fun `Should not return error effects by default`() =
        runTest {
            mockEnrollmentContext(listOf(failingZScoreAssignRule()))

            val ruleEffects =
                RuleEngineHelper(EvaluationType.Enrollment("enrollment"), rulesRepository).evaluate()

            assertTrue(ruleEffects.isEmpty())
        }

    @Test
    fun `Should resolve the attribute of a failed ASSIGN to an attribute variable in an enrollment`() =
        runTest {
            val failedAction =
                evaluateFailedAssign(
                    content = "#{weight_var}",
                    variables = listOf(attributeVariable("weight_var", "weightAttribute")),
                )

            assertEquals("weightAttribute", failedAction?.field())
            assertEquals(AttributeType.TRACKED_ENTITY_ATTRIBUTE.name, failedAction?.attributeType())
        }

    @Test
    fun `Should resolve a variable written with the A prefix`() =
        runTest {
            val failedAction =
                evaluateFailedAssign(
                    content = "A{weight_var}",
                    variables = listOf(attributeVariable("weight_var", "weightAttribute")),
                )

            assertEquals("weightAttribute", failedAction?.field())
        }

    @Test
    fun `Should resolve the last variable with the assigned name`() =
        runTest {
            val failedAction =
                evaluateFailedAssign(
                    content = "#{weight_var}",
                    variables =
                        listOf(
                            attributeVariable("weight_var", "firstAttribute"),
                            attributeVariable("weight_var", "lastAttribute"),
                        ),
                )

            assertEquals("lastAttribute", failedAction?.field())
        }

    @Test
    fun `Should not resolve a variable that the enrollment evaluation would not assign`() =
        runTest {
            val variables =
                listOf(
                    RuleVariableCurrentEvent("data_element_var", false, emptyList(), "wazDataElement", RuleValueType.NUMERIC),
                    RuleVariableCalculatedValue("calculated_var", false, emptyList(), "", RuleValueType.NUMERIC),
                    attributeVariable("empty_field_var", ""),
                )

            listOf("#{data_element_var}", "#{calculated_var}", "#{empty_field_var}", "#{unknown_var}").forEach {
                assertNull(it, evaluateFailedAssign(content = it, variables = variables)?.field())
            }
        }

    @Test
    fun `Should keep the field of a failed ASSIGN that already has one`() =
        runTest {
            val failedAction =
                evaluateFailedAssign(
                    content = "#{weight_var}",
                    variables = listOf(attributeVariable("weight_var", "weightAttribute")),
                    field = "waz",
                )

            assertEquals("waz", failedAction?.field())
        }

    private suspend fun evaluateFailedAssign(
        content: String,
        variables: List<RuleVariable>,
        field: String? = null,
    ): RuleAction? {
        val values = mutableMapOf("content" to content).apply { field?.let { put("field", it) } }
        mockEnrollmentContext(listOf(failingZScoreAssignRule(values = values)))
        whenever(rulesRepository.ruleVariables(any())) doReturn variables

        return RuleEngineHelper(
            EvaluationType.Enrollment("enrollment"),
            rulesRepository,
            includeErrorEffects = true,
        ).evaluate()
            .single()
            .error
            ?.failedAction
    }

    private fun attributeVariable(
        name: String,
        field: String,
    ) = RuleVariableAttribute(name, false, emptyList(), field, RuleValueType.NUMERIC)

    private fun failingZScoreAssignRule(values: Map<String, String> = mapOf("field" to "waz")) =
        Rule(
            condition = "true",
            actions =
                listOf(
                    RuleAction(
                        data = "d2:zScoreWFA(150, 35, 'female')",
                        type = ProgramRuleActionType.ASSIGN.name,
                        values = values,
                    ),
                ),
            uid = "zScoreRule",
            name = "Assign WAZ",
            programStage = null,
            priority = null,
        )

    private suspend fun mockEnrollmentContext(rules: List<Rule>) {
        whenever(rulesRepository.rules(any(), anyOrNull())) doReturn rules
        whenever(rulesRepository.ruleVariables(any())) doReturn emptyList()
        whenever(rulesRepository.supplementaryData(any())) doReturn RuleSupplementaryData()
        whenever(rulesRepository.constants()) doReturn emptyMap()
        whenever(rulesRepository.enrollmentEvents(any())) doReturn emptyList()
        whenever(rulesRepository.getRuleEnrollment(any())) doReturn createEnrollment()
        whenever(rulesRepository.queryAttributeValues(any())) doReturn emptyList()
        whenever(rulesRepository.enrollmentProgram(any())) doReturn Pair("program", "orgunit")
    }
}
