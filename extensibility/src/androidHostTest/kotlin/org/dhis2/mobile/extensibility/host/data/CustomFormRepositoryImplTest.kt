package org.dhis2.mobile.extensibility.host.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.error.DomainError
import org.dhis2.mobile.commons.error.DomainErrorMapper
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.common.FormType
import org.hisp.dhis.android.core.common.ObjectWithUid
import org.hisp.dhis.android.core.configuration.internal.DatabaseAccount
import org.hisp.dhis.android.core.dataentryform.DataEntryForm
import org.hisp.dhis.android.core.dataset.DataSet
import org.hisp.dhis.android.core.maintenance.D2Error
import org.hisp.dhis.android.core.maintenance.D2ErrorCode
import org.junit.Test
import org.mockito.Mockito
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomFormRepositoryImplTest {
    private val d2: D2 = mock(defaultAnswer = Mockito.RETURNS_DEEP_STUBS)
    private val domainErrorMapper: DomainErrorMapper = mock()
    private val testDispatcher = StandardTestDispatcher()
    private val repository =
        CustomFormRepositoryImpl(
            d2 = d2,
            dispatcher = Dispatcher(io = testDispatcher, main = testDispatcher, default = testDispatcher),
            domainErrorMapper = domainErrorMapper,
        )

    private val dataSetUid = "BfMAe6Itzgt"
    private val formUid = "dataEntryFormUid"
    private val d2Error =
        D2Error
            .builder()
            .errorCode(D2ErrorCode.UNEXPECTED)
            .errorDescription("db")
            .build()
    private val domainError = DomainError.DatabaseError("db")

    @Test
    fun `a data set whose form type is not custom has no custom form`() =
        runTest(testDispatcher) {
            givenDataSet(FormType.SECTION, formUid)

            assertNull(repository.customFormHtml(dataSetUid))
        }

    @Test
    fun `a data set that is not stored has no custom form`() =
        runTest(testDispatcher) {
            whenever(storedDataSet()).thenReturn(null)

            assertNull(repository.customFormHtml(dataSetUid))
        }

    @Test
    fun `a custom data set returns the HTML of its form`() =
        runTest(testDispatcher) {
            givenDataSet(FormType.CUSTOM, formUid)
            givenForm("<p>form</p>")

            assertEquals("<p>form</p>", repository.customFormHtml(dataSetUid))
        }

    @Test
    fun `a custom data set without a form returns empty HTML`() =
        runTest(testDispatcher) {
            givenDataSet(FormType.CUSTOM, formUid = null)

            assertEquals("", repository.customFormHtml(dataSetUid))
        }

    @Test
    fun `a custom data set whose form is not stored returns empty HTML`() =
        runTest(testDispatcher) {
            givenDataSet(FormType.CUSTOM, formUid)
            whenever(storedForm()).thenReturn(null)

            assertEquals("", repository.customFormHtml(dataSetUid))
        }

    @Test
    fun `an SDK error reading the data set becomes a domain error`() =
        runTest(testDispatcher) {
            whenever(storedDataSet()).thenAnswer { throw d2Error }
            whenever(domainErrorMapper.mapToDomainError(d2Error)).thenReturn(domainError)

            val thrown = assertFailsWith<DomainError> { repository.customFormHtml(dataSetUid) }

            assertEquals(domainError, thrown)
        }

    @Test
    fun `an SDK error reading the account becomes a domain error`() =
        runTest(testDispatcher) {
            whenever(d2.userModule().accountManager().suspendGetCurrentAccount()).thenAnswer { throw d2Error }
            whenever(domainErrorMapper.mapToDomainError(d2Error)).thenReturn(domainError)

            val thrown = assertFailsWith<DomainError> { repository.isSecureServer() }

            assertEquals(domainError, thrown)
        }

    @Test
    fun `a server reached over https is secure whatever the case of the scheme`() =
        runTest(testDispatcher) {
            givenServerUrl("HTTPS://play.dhis2.org/dev")

            assertTrue(repository.isSecureServer())
        }

    @Test
    fun `a server reached over http is not secure`() =
        runTest(testDispatcher) {
            givenServerUrl("http://play.dhis2.org/dev")

            assertFalse(repository.isSecureServer())
        }

    @Test
    fun `an unknown server is not secure`() =
        runTest(testDispatcher) {
            whenever(d2.userModule().accountManager().suspendGetCurrentAccount()).thenReturn(null)

            assertFalse(repository.isSecureServer())
        }

    private suspend fun givenDataSet(
        formType: FormType,
        formUid: String?,
    ) {
        val dataSet: DataSet = mock()
        whenever(dataSet.formType()).thenReturn(formType)
        whenever(dataSet.dataEntryForm()).thenReturn(formUid?.let { ObjectWithUid.create(it) })
        whenever(storedDataSet()).thenReturn(dataSet)
    }

    private suspend fun givenForm(html: String) {
        val form: DataEntryForm = mock()
        whenever(form.htmlCode()).thenReturn(html)
        whenever(storedForm()).thenReturn(form)
    }

    private suspend fun storedDataSet() =
        d2
            .dataSetModule()
            .dataSets()
            .uid(dataSetUid)
            .suspendGet()

    private suspend fun storedForm() =
        d2
            .dataEntryFormModule()
            .dataEntryForms()
            .uid(formUid)
            .suspendGet()

    private suspend fun givenServerUrl(serverUrl: String) {
        val account: DatabaseAccount = mock()
        whenever(account.serverUrl()).thenReturn(serverUrl)
        whenever(d2.userModule().accountManager().suspendGetCurrentAccount()).thenReturn(account)
    }
}
