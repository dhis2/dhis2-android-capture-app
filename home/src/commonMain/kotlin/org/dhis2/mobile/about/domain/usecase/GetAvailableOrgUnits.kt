package org.dhis2.mobile.about.domain.usecase

import org.dhis2.mobile.about.data.AboutRepository
import org.dhis2.mobile.commons.domain.UseCase
import org.hisp.dhis.mobile.ui.designsystem.component.OrgTreeItem
import kotlin.coroutines.cancellation.CancellationException

class GetAvailableOrgUnits(
    private val aboutRepository: AboutRepository,
) : UseCase<Unit, List<OrgTreeItem>> {
    override suspend fun invoke(input: Unit): Result<List<OrgTreeItem>> =
        try {
            val orgUnitTree =
                aboutRepository.serverOrgUnits().map { orgUnit ->
                    OrgTreeItem(
                        uid = orgUnit.uid,
                        label = orgUnit.label,
                        level = orgUnit.level,
                        canBeSelected = false,
                    )
                }
            Result.success(orgUnitTree)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Result.failure(error)
        }
}
