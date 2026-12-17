package org.dhis2.usescases.main.domain

import org.dhis2.commons.filters.FilterManager
import org.dhis2.mobile.commons.domain.UseCase
import org.dhis2.mobile.commons.error.DomainError
import org.dhis2.mobile.commons.reporting.CrashReportController
import org.dhis2.mobile.home.data.HomeRepository
import java.io.File

class DeleteAccount(
    private val filterManager: FilterManager,
    private val repository: HomeRepository,
    private val crashReportController: CrashReportController,
) : UseCase<File?, AccountCount> {
    override suspend fun invoke(input: File?): Result<AccountCount> =
        try {
            filterManager.clearAllFilters()
            input?.let { repository.clearCache(it.path) }
            repository.clearPreferences()
            repository.wipeAll()
            repository.deleteCurrentAccount()
            crashReportController.clearServer()
            val accountCount = repository.accountsCount()
            Result.success(accountCount)
        } catch (domainError: DomainError) {
            Result.failure(domainError)
        }
}
