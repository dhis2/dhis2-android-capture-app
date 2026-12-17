package org.dhis2.form.data

import kotlinx.coroutines.test.runTest
import okio.Path
import okio.Path.Companion.toPath
import org.dhis2.commons.data.EntryMode
import org.dhis2.commons.extensions.toDate
import org.dhis2.commons.network.NetworkUtils
import org.dhis2.commons.resources.ResourceManager
import org.dhis2.form.R
import org.dhis2.form.model.EnrollmentDetail
import org.dhis2.form.model.InvalidCategorySelection
import org.dhis2.form.model.ValueStoreResult
import org.dhis2.form.model.ValueStoreResult.VALUE_CHANGED
import org.dhis2.form.model.ValueStoreResult.VALUE_NOT_UNIQUE
import org.dhis2.mobile.commons.reporting.CrashReportController
import org.hisp.dhis.android.core.D2
import org.hisp.dhis.android.core.arch.helpers.ResourceContext
import org.hisp.dhis.android.core.category.Category
import org.hisp.dhis.android.core.category.CategoryCombo
import org.hisp.dhis.android.core.category.CategoryOption
import org.hisp.dhis.android.core.category.CategoryOptionCombo
import org.hisp.dhis.android.core.common.Access
import org.hisp.dhis.android.core.common.DataAccess
import org.hisp.dhis.android.core.common.FeatureType
import org.hisp.dhis.android.core.common.ObjectWithUid
import org.hisp.dhis.android.core.common.ValueType
import org.hisp.dhis.android.core.dataelement.DataElement
import org.hisp.dhis.android.core.enrollment.Enrollment
import org.hisp.dhis.android.core.enrollment.EnrollmentObjectRepository
import org.hisp.dhis.android.core.event.Event
import org.hisp.dhis.android.core.event.EventEditableStatus
import org.hisp.dhis.android.core.event.EventNonEditableReason
import org.hisp.dhis.android.core.event.EventObjectRepository
import org.hisp.dhis.android.core.maintenance.D2Error
import org.hisp.dhis.android.core.maintenance.D2ErrorCode
import org.hisp.dhis.android.core.option.Option
import org.hisp.dhis.android.core.option.OptionGroup
import org.hisp.dhis.android.core.trackedentity.TrackedEntityAttribute
import org.hisp.dhis.android.core.trackedentity.TrackedEntityAttributeValue
import org.hisp.dhis.android.core.trackedentity.TrackedEntityAttributeValueObjectRepository
import org.hisp.dhis.android.core.trackedentity.TrackedEntityDataValue
import org.hisp.dhis.android.core.trackedentity.TrackedEntityDataValueObjectRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.mockito.kotlin.wheneverBlocking
import java.util.Date
import java.util.GregorianCalendar

class FormValueStoreTest {
    private lateinit var attrValueStore: FormValueStore
    private lateinit var deValueStore: FormValueStore
    private lateinit var dvValueStore: FormValueStore
    private val d2: D2 = Mockito.mock(D2::class.java, Mockito.RETURNS_DEEP_STUBS)
    private val crashReportController: CrashReportController = mock()
    private val networkUtils: NetworkUtils = mock()
    private val resourceManager: ResourceManager = mock()
    private val enrollmentRepository: EnrollmentObjectRepository = mock()
    private val eventRepository: EventObjectRepository =
        mock {
            on { setAttributeOptionComboUid(any<String>()) } doReturn mock()
        }
    private val uniqueAttributeController: UniqueAttributeController = mock()

    @Before
    fun setUp() {
        attrValueStore =
            FormValueStore(
                d2,
                "recordUid",
                EntryMode.ATTR,
                enrollmentRepository,
                null,
                crashReportController,
                networkUtils,
                resourceManager,
                uniqueAttributeController,
            )
        deValueStore =
            FormValueStore(
                d2,
                "recordUid",
                EntryMode.DE,
                null,
                eventRepository,
                crashReportController,
                networkUtils,
                resourceManager,
                uniqueAttributeController,
            )
        dvValueStore =
            FormValueStore(
                d2,
                "recordUid",
                EntryMode.DV,
                null,
                null,
                crashReportController,
                networkUtils,
                resourceManager,
                uniqueAttributeController,
            )
    }

    @Test
    fun `Should build form value store`() {
        FormValueStore(
            d2,
            "recordUid",
            EntryMode.DV,
            null,
            null,
            crashReportController,
            networkUtils,
            resourceManager,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `Should throw exception when saving for data value entry mode`() {
        dvValueStore.save(
            uid = "uid",
            value = "value",
            extraData = null,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `Should throw exception when storing file for data value entry mode`() {
        dvValueStore.storeFile(
            uid = "uid",
            "filePath",
        )
    }

    @Test
    fun `Should return error updating value if file path is null for data element entry mode`() {
        val mockedDataElement: DataElement =
            mock {
                on { valueType() } doReturn ValueType.IMAGE
            }
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid(any())
                .blockingGet(),
        ) doReturn mockedDataElement
        val result =
            deValueStore.storeFile(
                uid = "uid",
                filePath = null,
            )

        assertTrue(result.valueStoreResult == ValueStoreResult.ERROR_UPDATING_VALUE)
    }

    @Test
    fun `Should return error updating value if file path is null for attribute entry mode`() {
        val mockedAttribute: TrackedEntityAttribute =
            mock {
                on { valueType() } doReturn ValueType.IMAGE
            }
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid(any())
                .blockingGet(),
        ) doReturn mockedAttribute
        val result =
            attrValueStore.storeFile(
                uid = "uid",
                filePath = null,
            )

        assertTrue(result.valueStoreResult == ValueStoreResult.ERROR_UPDATING_VALUE)
    }

    @Test
    fun `Should return error updating value when generating file resource`() {
        val mockedDataElement: DataElement =
            mock {
                on { valueType() } doReturn ValueType.FILE_RESOURCE
            }
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid(any())
                .blockingGet(),
        ) doReturn mockedDataElement
        whenever(
            d2.fileResourceModule().fileResources(),
        ) doReturn mock()
        // blockingProcessAndAdd does throw a D2Error, but it does not declare it, so the stub has to
        // go through an answer: Mockito rejects doThrow for a checked exception the method does not
        // list.
        val d2Error =
            D2Error
                .builder()
                .errorCode(D2ErrorCode.UNEXPECTED)
                .errorDescription("error test")
                .build()
        whenever(
            d2.fileResourceModule().fileResources().blockingProcessAndAdd(eq("filePath".toPath()), any()),
        ) doAnswer { throw d2Error }
        val result =
            deValueStore.storeFile(
                uid = "uid",
                filePath = "filePath",
            )

        assertTrue(result.valueStoreResult == ValueStoreResult.ERROR_UPDATING_VALUE)
    }

    @Test
    fun `Should return file resource uid result`() {
        val generatedUid = "fileResourceUid"
        val mockedDataElement: DataElement =
            mock {
                on { valueType() } doReturn ValueType.FILE_RESOURCE
            }
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid(any())
                .blockingGet(),
        ) doReturn mockedDataElement
        whenever(
            d2.fileResourceModule().fileResources(),
        ) doReturn mock()
        whenever(
            d2.fileResourceModule().fileResources().blockingProcessAndAdd(any<Path>(), any()),
        ) doReturn generatedUid
        val result =
            deValueStore.storeFile(
                uid = "uid",
                filePath = "filePath",
            )

        assertTrue(result.valueStoreResult == ValueStoreResult.FILE_SAVED)
        assertTrue(result.uid == generatedUid)
    }

    @Test
    fun `Should use FileContext when storing file resource for data element entry mode`() {
        val mockedDataElement: DataElement =
            mock {
                on { valueType() } doReturn ValueType.FILE_RESOURCE
            }
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid(any())
                .blockingGet(),
        ) doReturn mockedDataElement
        whenever(d2.fileResourceModule().fileResources()) doReturn mock()
        whenever(
            d2.fileResourceModule().fileResources().blockingProcessAndAdd(any<Path>(), any()),
        ) doReturn "fileResourceUid"

        deValueStore.storeFile(uid = "uid", filePath = "filePath")

        verify(d2.fileResourceModule().fileResources()).blockingProcessAndAdd(
            any<Path>(),
            argThat { this is ResourceContext.FileContext },
        )
    }

    @Test
    fun `Should use FileContext when storing file resource for attribute entry mode`() {
        val mockedAttribute: TrackedEntityAttribute =
            mock {
                on { valueType() } doReturn ValueType.FILE_RESOURCE
            }
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid(any())
                .blockingGet(),
        ) doReturn mockedAttribute
        whenever(d2.fileResourceModule().fileResources()) doReturn mock()
        whenever(
            d2.fileResourceModule().fileResources().blockingProcessAndAdd(any<Path>(), any()),
        ) doReturn "fileResourceUid"

        attrValueStore.storeFile(uid = "uid", filePath = "filePath")

        verify(d2.fileResourceModule().fileResources()).blockingProcessAndAdd(
            any<Path>(),
            argThat { this is ResourceContext.FileContext },
        )
    }

    @Test
    fun `Should use ProgramImageContext when storing image for attribute entry mode`() {
        val generatedUid = "fileResourceUid"
        val programUid = "programUid"
        val mockedAttribute: TrackedEntityAttribute =
            mock {
                on { valueType() } doReturn ValueType.IMAGE
            }
        val mockedEnrollment: Enrollment =
            mock {
                on { program() } doReturn programUid
            }
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid(any())
                .blockingGet(),
        ) doReturn mockedAttribute
        whenever(enrollmentRepository.blockingGet()) doReturn mockedEnrollment
        whenever(d2.fileResourceModule().fileResources()) doReturn mock()
        whenever(
            d2.fileResourceModule().fileResources().blockingProcessAndAdd(any<Path>(), any()),
        ) doReturn generatedUid

        val result = attrValueStore.storeFile(uid = "uid", filePath = "filePath")

        verify(d2.fileResourceModule().fileResources()).blockingProcessAndAdd(
            any<Path>(),
            argThat {
                (this as? ResourceContext.ImageContext.ProgramImageContext)?.let {
                    it.programUid == programUid && it.resourceUid == "uid"
                } ?: false
            },
        )
        assertTrue(result.valueStoreResult == ValueStoreResult.FILE_SAVED)
        assertTrue(result.uid == generatedUid)
    }

    @Test
    fun `Should use the event program as ProgramImageContext when storing image for data element entry mode`() {
        val generatedUid = "fileResourceUid"
        val programUid = "programUid"
        val mockedDataElement: DataElement =
            mock {
                on { valueType() } doReturn ValueType.IMAGE
            }
        val mockedEvent: Event =
            mock {
                on { program() } doReturn programUid
            }
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid(any())
                .blockingGet(),
        ) doReturn mockedDataElement
        whenever(eventRepository.blockingGet()) doReturn mockedEvent
        whenever(d2.fileResourceModule().fileResources()) doReturn mock()
        whenever(
            d2.fileResourceModule().fileResources().blockingProcessAndAdd(any<Path>(), any()),
        ) doReturn generatedUid

        val result = deValueStore.storeFile(uid = "uid", filePath = "filePath")

        verify(d2.fileResourceModule().fileResources()).blockingProcessAndAdd(
            any<Path>(),
            argThat {
                (this as? ResourceContext.ImageContext.ProgramImageContext)?.let {
                    it.programUid == programUid && it.resourceUid == "uid"
                } ?: false
            },
        )
        assertTrue(result.valueStoreResult == ValueStoreResult.FILE_SAVED)
        assertTrue(result.uid == generatedUid)
    }

    @Test
    fun `Should set enrollment date`() {
        val uid = EnrollmentDetail.ENROLLMENT_DATE_UID.name
        val result = attrValueStore.save(uid, "2023-01-01'T'00:00:00", null)
        assertTrue(result.valueStoreResult == VALUE_CHANGED)
    }

    @Test
    fun `Should set incident date`() {
        val uid = EnrollmentDetail.INCIDENT_DATE_UID.name
        val result = attrValueStore.save(uid, "2023-01-01'T'00:00:00", null)
        assertTrue(result.valueStoreResult == VALUE_CHANGED)
    }

    @Test
    fun `Should set enrollment org unit`() {
        val uid = EnrollmentDetail.ORG_UNIT_UID.name
        val result = attrValueStore.save(uid, "orgUnitUid", null)
        verify(enrollmentRepository).setOrganisationUnitUid("orgUnitUid")
        assertTrue(result.valueStoreResult == VALUE_CHANGED)
    }

    @Test
    fun `Should set tei coordinate`() {
        val uid = EnrollmentDetail.TEI_COORDINATES_UID.name
        val point = "[12.0, 12.0]"
        whenever(
            d2.trackedEntityModule().trackedEntityInstances().uid(any()),
        ) doReturn mock()
        val mockedEnrollment: Enrollment =
            mock {
                on { trackedEntityInstance() } doReturn "teiUid"
            }
        whenever(
            enrollmentRepository.blockingGet(),
        ) doReturn mockedEnrollment
        whenever(
            d2.trackedEntityModule().trackedEntityInstances().uid("teiUid"),
        ) doReturn mock()
        val result = attrValueStore.save(uid, point, FeatureType.POINT.name)
        verify(d2.trackedEntityModule().trackedEntityInstances().uid("teiUid")).setGeometry(any())
        assertTrue(result.valueStoreResult == VALUE_CHANGED)
    }

    @Test
    fun `Should set enrollment coordinate`() {
        val uid = EnrollmentDetail.ENROLLMENT_COORDINATES_UID.name
        val point = "[12.0, 12.0]"
        val result = attrValueStore.save(uid, point, FeatureType.POINT.name)
        verify(enrollmentRepository).setGeometry(any())
        assertTrue(result.valueStoreResult == VALUE_CHANGED)
    }

    @Test
    fun `Should throw exception when updating enrollment coordinate`() {
        val uid = EnrollmentDetail.ENROLLMENT_COORDINATES_UID.name
        val point = "[12.0, 12.0]"
        whenever(
            enrollmentRepository.setGeometry(any()),
        ) doThrow
            D2Error
                .builder()
                .errorCode(D2ErrorCode.UNEXPECTED)
                .errorDescription("error test")
                .build()
        val result = attrValueStore.save(uid, point, FeatureType.POINT.name)
        verify(enrollmentRepository).setGeometry(any())
        verify(crashReportController).trackError(any(), any())
        assertTrue(result.valueStoreResult == ValueStoreResult.ERROR_UPDATING_VALUE)
    }

    @Test
    fun `Trying to save an unique attribute should return a valid response`() {
        mockCheckUniqueFilter()

        val result = attrValueStore.save("uid", "uniqueValue", null)

        assertEquals(result.valueStoreResult, VALUE_NOT_UNIQUE)
    }

    @Test
    fun `Trying to save a null unique attribute should return a valid response`() {
        mockCheckUniqueFilter()

        val result = attrValueStore.save("uid", null, null)

        assertEquals(result.valueStoreResult, ValueStoreResult.VALUE_HAS_NOT_CHANGED)
    }

    private fun mockCheckUniqueFilter() {
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedUniqueAttribute()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid"),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid")
                .byTrackedEntityInstance(),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid")
                .byTrackedEntityInstance()
                .neq("recordUid"),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid")
                .byTrackedEntityInstance()
                .neq("recordUid")
                .byValue(),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid")
                .byTrackedEntityInstance()
                .neq("recordUid")
                .byValue()
                .eq("uniqueValue"),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid")
                .byTrackedEntityInstance()
                .neq("recordUid")
                .byValue()
                .eq("uniqueValue")
                .blockingGet(),
        ) doReturn mockedAttributeValueList()
    }

    @Test
    fun `Trying to save an unique attribute should return a not unique response online`() {
        mockOnlineCheckUniqueFilter(unique = true, orgUnitScope = false, checkResult = false)
        val result = attrValueStore.save("uid", "uniqueValue", null)
        assertEquals(result.valueStoreResult, VALUE_NOT_UNIQUE)
    }

    @Test
    fun `Trying to save a null unique attribute should return a unique response online`() {
        mockOnlineCheckUniqueFilter(unique = true, orgUnitScope = false, checkResult = false)
        val result = attrValueStore.save("uid", null, null)
        assertEquals(result.valueStoreResult, ValueStoreResult.VALUE_HAS_NOT_CHANGED)
    }

    @Test
    fun `Trying to save a non unique attribute should return a unique response online`() {
        mockOnlineCheckUniqueFilter(unique = false, orgUnitScope = false, checkResult = false)
        val result = attrValueStore.save("uid", "value", null)
        assertEquals(result.valueStoreResult, VALUE_CHANGED)
    }

    private fun mockOnlineCheckUniqueFilter(
        unique: Boolean,
        orgUnitScope: Boolean,
        checkResult: Boolean,
    ) {
        whenever(networkUtils.isOnline()) doReturn true
        val mockedEnrollment: Enrollment =
            mock {
                on { program() } doReturn "programUid"
            }
        whenever(enrollmentRepository.blockingGet()) doReturn mockedEnrollment
        val mockedAttr: TrackedEntityAttribute =
            mock {
                on { uid() } doReturn "uid"
                on { unique() } doReturn unique
                on { orgUnitScope() } doReturn orgUnitScope
            }
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedAttr

        whenever(
            uniqueAttributeController.checkAttributeOnline(
                orgUnitScope,
                "programUid",
                "teiUid",
                "uid",
                "uniqueValue",
            ),
        ) doReturn checkResult
    }

    @Test
    fun `Trying to save an attribute should return a valid response`() {
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedAttribute()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid"),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid")
                .byValue(),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid")
                .byValue()
                .eq("uniqueValue"),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid")
                .byValue()
                .eq("uniqueValue")
                .blockingGet(),
        ) doReturn mockedAttributeValueList()

        val result = attrValueStore.save("uid", "uniqueValue", null)
        assertEquals(result.valueStoreResult, VALUE_CHANGED)
    }

    @Test
    fun `Should log error when trying to save an attribute`() {
        val mockedRepository: TrackedEntityAttributeValueObjectRepository =
            mock {
                on { blockingExists() } doReturn false
                on { blockingSet(any()) } doThrow
                    D2Error
                        .builder()
                        .errorCode(D2ErrorCode.UNEXPECTED)
                        .errorDescription("error test")
                        .build()
            }
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .value("uid", "recordUid"),
        ) doReturn mockedRepository
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedAttribute()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid"),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid")
                .byValue(),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid")
                .byValue()
                .eq("uniqueValue"),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .byTrackedEntityAttribute()
                .eq("uid")
                .byValue()
                .eq("uniqueValue")
                .blockingGet(),
        ) doReturn mockedAttributeValueList()

        val result = attrValueStore.save("uid", "uniqueValue", null)
        verify(crashReportController).addBreadCrumb(
            "blockingSetCheck Crash",
            "Attribute: uid," +
                "" + " value: uniqueValue",
        )
    }

    @Test
    fun `Trying to save a DataElement should return a valid response`() {
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedDataElement()

        val result = deValueStore.save("uid", "value", null)

        assertEquals(result.valueStoreResult, VALUE_CHANGED)
    }

    @Test
    fun `Null value should remove`() {
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedDataElement()
        whenever(
            d2.trackedEntityModule().trackedEntityDataValues().value(
                "recordUid",
                "uid",
            ),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityDataValues()
                .value(
                    "recordUid",
                    "uid",
                ).blockingExists(),
        ) doReturn true
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityDataValues()
                .value(
                    "recordUid",
                    "uid",
                ).blockingGet(),
        ) doReturn mockedDataElementValue()

        val result = deValueStore.save("uid", null, null)

        assertEquals(result.valueStoreResult, VALUE_CHANGED)
    }

    @Test
    fun `Uid which is not linked to a DE or an ATTR should end with correct result`() {
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid("wrongUid")
                .blockingExists(),
        ) doReturn false
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid("wrongUid")
                .blockingExists(),
        ) doReturn false

        val testSubscriber = deValueStore.saveWithTypeCheck("wrongUid", "test").test()

        testSubscriber.assertValueCount(1)
        testSubscriber.assertValue {
            it.valueStoreResult == ValueStoreResult.UID_IS_NOT_DE_OR_ATTR
        }
    }

    @Test
    fun `Should not delete data element value if field is option set`() {
        whenever(
            d2
                .optionModule()
                .options()
                .uid("optionUid")
                .blockingGet(),
        ) doReturn
            Option
                .builder()
                .name("optionName")
                .uid("optionUid")
                .code("optionCode")
                .optionSet(ObjectWithUid.create("optionSetUid"))
                .build()
        whenever(
            d2.trackedEntityModule().trackedEntityAttributeValues().value(
                "recordUid",
                "fieldUid",
            ),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityDataValues()
                .value(
                    "recordUid",
                    "fieldUid",
                ).blockingExists(),
        ) doReturn true

        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityDataValues()
                .value(
                    "recordUid",
                    "fieldUid",
                ).blockingGet(),
        ) doReturn
            TrackedEntityDataValue
                .builder()
                .dataElement("fieldUid")
                .event("recordUid")
                .value("optionCode")
                .build()
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid("fieldUid")
                .blockingGet(),
        ) doReturn
            DataElement
                .builder()
                .uid("fieldUid")
                .valueType(ValueType.TEXT)
                .categoryCombo(ObjectWithUid.create("categoryComboUid"))
                .build()
        val storeResult =
            deValueStore.deleteOptionValueIfSelected(
                "fieldUid",
                "optionUid",
            )
        assert(storeResult.valueStoreResult == VALUE_CHANGED)
    }

    @Test
    fun `Should delete data element value if field is option set`() {
        whenever(
            d2
                .optionModule()
                .options()
                .uid("optionUid")
                .blockingGet(),
        ) doReturn
            Option
                .builder()
                .name("optionName")
                .uid("optionUid")
                .code("optionCode")
                .optionSet(ObjectWithUid.create("optionSetUid"))
                .build()
        whenever(
            d2.trackedEntityModule().trackedEntityDataValues().value(
                "recordUid",
                "fieldUid",
            ),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityDataValues()
                .value(
                    "recordUid",
                    "fieldUid",
                ).blockingExists(),
        ) doReturn false
        val storeResult = deValueStore.deleteOptionValueIfSelected("fieldUid", "optionUid")
        assert(
            storeResult.valueStoreResult == ValueStoreResult.VALUE_HAS_NOT_CHANGED,
        )
    }

    @Test
    fun `Should not delete attribute value if field is option set`() {
        whenever(
            d2
                .optionModule()
                .options()
                .uid("optionUid")
                .blockingGet(),
        ) doReturn
            Option
                .builder()
                .name("optionName")
                .uid("optionUid")
                .code("optionCode")
                .optionSet(ObjectWithUid.create("optionSetUid"))
                .build()
        whenever(
            d2.trackedEntityModule().trackedEntityAttributeValues().value(
                "recordUid",
                "fieldUid",
            ),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .value(
                    "fieldUid",
                    "recordUid",
                ).blockingExists(),
        ) doReturn true

        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .value(
                    "fieldUid",
                    "recordUid",
                ).blockingGet(),
        ) doReturn
            TrackedEntityAttributeValue
                .builder()
                .trackedEntityAttribute("fieldUid")
                .trackedEntityInstance("recordUid")
                .value("optionCode")
                .build()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid("fieldUid")
                .blockingGet(),
        ) doReturn
            TrackedEntityAttribute
                .builder()
                .uid("fieldUid")
                .valueType(ValueType.TEXT)
                .build()
        val storeResult =
            attrValueStore.deleteOptionValueIfSelected(
                "fieldUid",
                "optionUid",
            )
        assert(storeResult.valueStoreResult == VALUE_CHANGED)
    }

    @Test
    fun `Should delete attribute value if field is option set`() {
        whenever(
            d2
                .optionModule()
                .options()
                .uid("optionUid")
                .blockingGet(),
        ) doReturn
            Option
                .builder()
                .name("optionName")
                .uid("optionUid")
                .code("optionCode")
                .optionSet(ObjectWithUid.create("optionSetUid"))
                .build()
        whenever(
            d2.trackedEntityModule().trackedEntityAttributeValues().value(
                "fieldUid",
                "recordUid",
            ),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .value(
                    "fieldUid",
                    "recordUid",
                ).blockingExists(),
        ) doReturn false
        val storeResult = attrValueStore.deleteOptionValueIfSelected("fieldUid", "optionUid")
        assert(
            storeResult.valueStoreResult == ValueStoreResult.VALUE_HAS_NOT_CHANGED,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `Should throw exception when deleting option value in data value entry mode`() {
        val storeResult = dvValueStore.deleteOptionValueIfSelected("fieldUid", "optionUid")
        assert(
            storeResult.valueStoreResult == ValueStoreResult.VALUE_HAS_NOT_CHANGED,
        )
    }

    @Test
    fun `Should delete data element value if not in group`() {
        mockOptionsInGroup()
        val mockedDataValueRepository: TrackedEntityDataValueObjectRepository =
            mock {
                on { blockingExists() } doReturn true
                on { blockingGet() } doReturn
                    TrackedEntityDataValue
                        .builder()
                        .event("recordUid")
                        .dataElement("uid")
                        .value("option_code_1")
                        .build()
            }
        whenever(
            d2.trackedEntityModule().trackedEntityDataValues().value("recordUid", "uid"),
        ) doReturn mockedDataValueRepository

        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedDataElement()

        val result =
            deValueStore.deleteOptionValueIfSelectedInGroup(
                field = "uid",
                optionGroupUid = "optionGroupUid",
                isInGroup = true,
            )
        assertTrue(result.valueStoreResult == ValueStoreResult.VALUE_CHANGED)
    }

    @Test
    fun `Should not delete data element value if does not exist`() {
        mockOptionsInGroup()
        val mockedDataValueRepository: TrackedEntityDataValueObjectRepository =
            mock {
                on { blockingExists() } doReturn false
                on { blockingGet() } doReturn
                    TrackedEntityDataValue
                        .builder()
                        .event("recordUid")
                        .dataElement("uid")
                        .value("option_code_1")
                        .build()
            }
        whenever(
            d2.trackedEntityModule().trackedEntityDataValues().value("recordUid", "uid"),
        ) doReturn mockedDataValueRepository

        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedDataElement()

        val result =
            deValueStore.deleteOptionValueIfSelectedInGroup(
                field = "uid",
                optionGroupUid = "optionGroupUid",
                isInGroup = true,
            )
        assertTrue(result.valueStoreResult == ValueStoreResult.VALUE_HAS_NOT_CHANGED)
    }

    @Test
    fun `Should not delete data element value if not in group`() {
        mockOptionsInGroup()
        val mockedDataValueRepository: TrackedEntityDataValueObjectRepository =
            mock {
                on { blockingExists() } doReturn true
                on { blockingGet() } doReturn
                    TrackedEntityDataValue
                        .builder()
                        .event("recordUid")
                        .dataElement("uid")
                        .value("option_code_3")
                        .build()
            }
        whenever(
            d2.trackedEntityModule().trackedEntityDataValues().value("recordUid", "uid"),
        ) doReturn mockedDataValueRepository

        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedDataElement()

        val result =
            deValueStore.deleteOptionValueIfSelectedInGroup(
                field = "uid",
                optionGroupUid = "optionGroupUid",
                isInGroup = true,
            )
        assertTrue(result.valueStoreResult == ValueStoreResult.VALUE_HAS_NOT_CHANGED)
    }

    @Test
    fun `Should delete attribute value if not in group`() {
        mockOptionsInGroup()
        val mockedDataValueRepository: TrackedEntityAttributeValueObjectRepository =
            mock {
                on { blockingExists() } doReturn true
                on { blockingGet() } doReturn
                    TrackedEntityAttributeValue
                        .builder()
                        .trackedEntityInstance("recordUid")
                        .trackedEntityAttribute("uid")
                        .value("option_code_1")
                        .build()
            }
        whenever(
            d2.trackedEntityModule().trackedEntityAttributeValues().value("uid", "recordUid"),
        ) doReturn mockedDataValueRepository

        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedAttribute()

        val result =
            attrValueStore.deleteOptionValueIfSelectedInGroup(
                field = "uid",
                optionGroupUid = "optionGroupUid",
                isInGroup = true,
            )
        assertTrue(result.valueStoreResult == ValueStoreResult.VALUE_CHANGED)
    }

    @Test
    fun `Should not delete attribute value if does not exist`() {
        mockOptionsInGroup()
        val mockedDataValueRepository: TrackedEntityAttributeValueObjectRepository =
            mock {
                on { blockingExists() } doReturn false
                on { blockingGet() } doReturn
                    TrackedEntityAttributeValue
                        .builder()
                        .trackedEntityInstance("recordUid")
                        .trackedEntityAttribute("uid")
                        .value("option_code_1")
                        .build()
            }
        whenever(
            d2.trackedEntityModule().trackedEntityAttributeValues().value("uid", "recordUid"),
        ) doReturn mockedDataValueRepository

        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedAttribute()

        val result =
            attrValueStore.deleteOptionValueIfSelectedInGroup(
                field = "uid",
                optionGroupUid = "optionGroupUid",
                isInGroup = true,
            )
        assertTrue(result.valueStoreResult == ValueStoreResult.VALUE_HAS_NOT_CHANGED)
    }

    @Test
    fun `Should not delete attribute value if not in group`() {
        mockOptionsInGroup()
        val mockedDataValueRepository: TrackedEntityAttributeValueObjectRepository =
            mock {
                on { blockingExists() } doReturn true
                on { blockingGet() } doReturn
                    TrackedEntityAttributeValue
                        .builder()
                        .trackedEntityInstance("recordUid")
                        .trackedEntityAttribute("uid")
                        .value("option_code_3")
                        .build()
            }
        whenever(
            d2.trackedEntityModule().trackedEntityAttributeValues().value("uid", "recordUid"),
        ) doReturn mockedDataValueRepository

        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid("uid")
                .blockingGet(),
        ) doReturn mockedAttribute()

        val result =
            attrValueStore.deleteOptionValueIfSelectedInGroup(
                field = "uid",
                optionGroupUid = "optionGroupUid",
                isInGroup = true,
            )
        assertTrue(result.valueStoreResult == ValueStoreResult.VALUE_HAS_NOT_CHANGED)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `Should throw exception when deleting option value`() {
        mockOptionsInGroup()
        dvValueStore.deleteOptionValueIfSelectedInGroup(
            field = "uid",
            optionGroupUid = "optionGroupUid",
            isInGroup = true,
        )
    }

    private fun mockOptionsInGroup() {
        val mockedOption1: Option =
            mock {
                on { uid() } doReturn "option_1"
                on { code() } doReturn "option_code_1"
            }
        val mockedOption2: Option =
            mock {
                on { uid() } doReturn "option_2"
                on { code() } doReturn "option_code_2"
            }
        val mockedOptionGroup: OptionGroup =
            mock {
                on { options() } doReturn
                    listOf(
                        ObjectWithUid.create("option_1"),
                        ObjectWithUid.create("option_2"),
                    )
            }

        whenever(
            d2
                .optionModule()
                .optionGroups()
                .withOptions()
                .uid("optionGroupUid")
                .blockingGet(),
        ) doReturn mockedOptionGroup

        whenever(
            d2
                .optionModule()
                .options()
                .uid("option_1")
                .blockingGet(),
        ) doReturn mockedOption1
        whenever(
            d2
                .optionModule()
                .options()
                .uid("option_2")
                .blockingGet(),
        ) doReturn mockedOption2
    }

    @Test
    fun `Should return error when saving null value for a DE and no previous value exist`() {
        val testingUid = "uid"
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid(testingUid)
                .blockingExists(),
        ) doReturn true
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityDataValues()
                .value("recordUid", testingUid),
        ) doReturn mock()
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid(testingUid)
                .blockingGet(),
        ) doReturn
            DataElement
                .builder()
                .uid(testingUid)
                .valueType(ValueType.TEXT)
                .categoryCombo(ObjectWithUid.create("categoryComboUid"))
                .build()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityDataValues()
                .value("recordUid", testingUid)
                .blockingExists(),
        ) doReturn false
        deValueStore
            .saveWithTypeCheck(testingUid, null)
            .test()
            .assertNoErrors()
            .assertValue { result ->
                result.valueStoreResult == ValueStoreResult.VALUE_HAS_NOT_CHANGED
            }
    }

    @Test
    fun `Should return error when saving null value for an attr and no previous value exist`() {
        val testingUid = "uid"
        whenever(
            d2
                .dataElementModule()
                .dataElements()
                .uid(testingUid)
                .blockingExists(),
        ) doReturn false
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid(testingUid)
                .blockingExists(),
        ) doReturn true
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid(testingUid)
                .blockingGet(),
        ) doReturn
            TrackedEntityAttribute
                .builder()
                .uid(testingUid)
                .unique(false)
                .build()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .value(testingUid, "recordUid"),
        ) doReturn mock()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributes()
                .uid(testingUid)
                .blockingGet(),
        ) doReturn
            TrackedEntityAttribute
                .builder()
                .uid(testingUid)
                .valueType(ValueType.TEXT)
                .build()
        whenever(
            d2
                .trackedEntityModule()
                .trackedEntityAttributeValues()
                .value(testingUid, "recordUid")
                .blockingExists(),
        ) doReturn false
        deValueStore
            .saveWithTypeCheck(testingUid, null)
            .test()
            .assertNoErrors()
            .assertValue { result ->
                result.valueStoreResult == ValueStoreResult.VALUE_HAS_NOT_CHANGED
            }
    }

    @Test
    fun `should save event details category option combo`() {
        val uid = "categoryComboUid"
        val value = "capOptionUid1, capOptionUid2"
        val categoryOptionComboUid = "categoryOptionComboUid"

        mockGetCategoryOptionComboUid(
            categoryComboUid = uid,
            categoryOptionsUids = value.split(","),
            categoryOptionComboUid = categoryOptionComboUid,
        )

        val result = deValueStore.save("EVENT_CATEGORY_COMBO_UID-$uid", value, null)

        verify(eventRepository).setAttributeOptionComboUid(categoryOptionComboUid)
        assertEquals(result.valueStoreResult, VALUE_CHANGED)
    }

    @Test
    fun `should not save value when clear event details category option combo`() {
        val uid = "categoryComboUid"

        val result = deValueStore.save("EVENT_CATEGORY_COMBO_UID-$uid", null, null)

        verifyNoInteractions(eventRepository)
        assertEquals(result.valueStoreResult, ValueStoreResult.VALUE_HAS_NOT_CHANGED)
    }

    @Test
    fun `should save enrollment category option combo when every category is selected`() {
        val uid = "categoryComboUid"
        val value = "catOptionUid1,catOptionUid2"
        val categoryOptionComboUid = "categoryOptionComboUid"

        mockGetCategoryOptionComboUid(
            categoryComboUid = uid,
            categoryOptionsUids = value.split(","),
            categoryOptionComboUid = categoryOptionComboUid,
        )

        val result = attrValueStore.save("ENROLLMENT_CATEGORY_COMBO_UID-$uid", value, null)

        verify(enrollmentRepository).setAttributeOptionComboUid(categoryOptionComboUid)
        assertEquals(EnrollmentRepository.ENROLLMENT_CATEGORY_COMBO_UID, result.uid)
        assertEquals(VALUE_CHANGED, result.valueStoreResult)
    }

    @Test
    fun `should not save enrollment category option combo for a partial selection`() {
        mockGetCategoryOptionComboUid(
            categoryComboUid = "categoryComboUid",
            categoryOptionsUids = listOf("catOptionUid1"),
            categoryOptionComboUid = null,
        )

        val result =
            attrValueStore.save("ENROLLMENT_CATEGORY_COMBO_UID-categoryComboUid", "catOptionUid1", null)

        verifyNoInteractions(enrollmentRepository)
        assertEquals(ValueStoreResult.VALUE_HAS_NOT_CHANGED, result.valueStoreResult)
    }

    @Test
    fun `should not save enrollment category option combo when the selection is cleared`() {
        val result = attrValueStore.save("ENROLLMENT_CATEGORY_COMBO_UID-categoryComboUid", null, null)

        verifyNoInteractions(enrollmentRepository)
        assertEquals(ValueStoreResult.VALUE_HAS_NOT_CHANGED, result.valueStoreResult)
    }

    @Test
    fun `should save event details report date`() {
        val uid = EventRepository.EVENT_REPORT_DATE_UID
        val dateValue = "2023-01-01'T'00:00:00"
        val result = deValueStore.save(uid, dateValue, null)

        verify(eventRepository).setEventDate(dateValue.toDate())
        assertEquals(result.valueStoreResult, VALUE_CHANGED)
    }

    @Test
    fun `should not save value when clear event details report date`() {
        val uid = EventRepository.EVENT_REPORT_DATE_UID

        val result = deValueStore.save(uid, null, null)

        verifyNoInteractions(eventRepository)
        assertEquals(result.valueStoreResult, ValueStoreResult.VALUE_HAS_NOT_CHANGED)
    }

    @Test
    fun `should not save value when clear event details org unit`() {
        val uid = EventRepository.EVENT_ORG_UNIT_UID

        val result = deValueStore.save(uid, null, null)

        verifyNoInteractions(eventRepository)
        assertEquals(result.valueStoreResult, ValueStoreResult.VALUE_HAS_NOT_CHANGED)
    }

    @Test
    fun `should clear the attribute option combo when the new report date is outside an option range`() {
        givenEventAttributeOptionCombo(
            eventDate = date(2025, 6, 1),
            options = listOf(categoryOption(startDate = date(2026, 1, 1), endDate = date(2026, 12, 31))),
        )
        givenCategoryOptionErrors()

        val result = deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-06-01", null)

        verify(eventRepository).setAttributeOptionComboUid(null)
        assertEquals(VALUE_CHANGED, result.valueStoreResult)
        assertEquals(
            mapOf(CATEGORY_COMBO_FIELD_UID to invalidSelection(OPTION_UID to DATE_ERROR)),
            result.invalidCategorySelections,
        )
    }

    @Test
    fun `should show the error only on the category whose option is no longer valid`() {
        givenEventAttributeOptionCombo(
            eventDate = date(2025, 6, 1),
            options =
                listOf(
                    categoryOption(startDate = date(2026, 1, 1)),
                    categoryOption(uid = VALID_OPTION_UID, name = "Funding A"),
                ),
        )
        givenCategoryOptionErrors()

        val result = deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-06-01", null)

        verify(eventRepository).setAttributeOptionComboUid(null)
        assertEquals(
            mapOf(
                CATEGORY_COMBO_FIELD_UID to
                    invalidSelection(OPTION_UID to DATE_ERROR, validOptionUids = listOf(VALID_OPTION_UID)),
            ),
            result.invalidCategorySelections,
        )
    }

    @Test
    fun `should check the cleared attribute option combo again and restore it when the date is valid`() {
        val options = listOf(categoryOption(startDate = date(2026, 1, 1)))
        givenCategoryOptionErrors()
        givenEventAttributeOptionCombo(options = options, eventDate = date(2025, 6, 1))
        deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-06-01", null)

        // Another date that is still invalid gives the same selection
        givenEventAttributeOptionCombo(options, eventDate = date(2025, 7, 1), eventAttributeOptionComboUid = null)
        val stillInvalid = deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-07-01", null)
        assertEquals(
            mapOf(CATEGORY_COMBO_FIELD_UID to invalidSelection(OPTION_UID to DATE_ERROR)),
            stillInvalid.invalidCategorySelections,
        )
        verify(eventRepository).setAttributeOptionComboUid(null)

        // Back to a valid date, the cleared attribute option combo is restored
        givenEventAttributeOptionCombo(options, eventDate = date(2026, 6, 1), eventAttributeOptionComboUid = null)
        val valid = deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2026-06-01", null)
        assertTrue(valid.invalidCategorySelections.isEmpty())
        verify(eventRepository).setAttributeOptionComboUid(AOC_UID)
    }

    @Test
    fun `should keep what the user changed in the cleared combo when the date changes again`() {
        val options =
            listOf(
                categoryOption(startDate = date(2026, 1, 1)),
                categoryOption(uid = VALID_OPTION_UID, name = "Funding A"),
            )
        givenCategoryOptionErrors()
        givenEventAttributeOptionCombo(options = options, eventDate = date(2025, 6, 1))
        deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-06-01", null)

        // The user clears the option that was kept selected
        deValueStore.save(CATEGORY_COMBO_FIELD_UID, "", null)
        givenEventAttributeOptionCombo(options, eventDate = date(2025, 7, 1), eventAttributeOptionComboUid = null)
        val result = deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-07-01", null)

        assertEquals(
            mapOf(CATEGORY_COMBO_FIELD_UID to invalidSelection(OPTION_UID to DATE_ERROR)),
            result.invalidCategorySelections,
        )
    }

    @Test
    fun `should keep the attribute option combo when the selection is read-only`() {
        givenEventAttributeOptionCombo(
            eventDate = date(2025, 6, 1),
            options =
                listOf(
                    categoryOption(startDate = date(2026, 1, 1)),
                    categoryOption(uid = VALID_OPTION_UID, canWrite = false),
                ),
        )

        val result = deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-06-01", null)

        verify(eventRepository, never()).setAttributeOptionComboUid(null)
        assertTrue(result.invalidCategorySelections.isEmpty())
    }

    @Test
    fun `should show the error on the field when the invalid option is in no category of the combo`() {
        givenEventAttributeOptionCombo(
            eventDate = date(2025, 6, 1),
            options = listOf(categoryOption(startDate = date(2026, 1, 1))),
        )
        wheneverBlocking {
            d2
                .categoryModule()
                .categoryOptions()
                .byCategoryUid(categoryUid(OPTION_UID))
                .suspendGet()
        } doReturn emptyList()
        givenCategoryOptionErrors()

        val result = deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-06-01", null)

        verify(eventRepository).setAttributeOptionComboUid(null)
        assertEquals(
            mapOf(CATEGORY_COMBO_FIELD_UID to InvalidCategorySelection(emptyMap(), emptyList(), fieldError = DATE_ERROR)),
            result.invalidCategorySelections,
        )
    }

    @Test
    fun `should keep the attribute option combo when the new report date is inside the option range`() {
        givenEventAttributeOptionCombo(
            eventDate = date(2026, 6, 1),
            options = listOf(categoryOption(startDate = date(2026, 1, 1), endDate = date(2026, 12, 31))),
        )

        val result = deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2026-06-01", null)

        verify(eventRepository, never()).setAttributeOptionComboUid(null)
        assertTrue(result.invalidCategorySelections.isEmpty())
    }

    @Test
    fun `should clear the attribute option combo when the new org unit does not have the option`() {
        givenEventAttributeOptionCombo(
            orgUnitUid = "otherOrgUnitUid",
            options = listOf(categoryOption(orgUnits = listOf(ObjectWithUid.create("orgUnitUid")))),
        )
        givenCategoryOptionErrors()

        val result = deValueStore.save(EventRepository.EVENT_ORG_UNIT_UID, "otherOrgUnitUid", null)

        verify(eventRepository).setAttributeOptionComboUid(null)
        assertEquals(
            mapOf(CATEGORY_COMBO_FIELD_UID to invalidSelection(OPTION_UID to ORG_UNIT_ERROR)),
            result.invalidCategorySelections,
        )
    }

    @Test
    fun `should keep the attribute option combo when the user only lacks write access to the option`() {
        givenEventAttributeOptionCombo(
            eventDate = date(2026, 6, 1),
            options = listOf(categoryOption(canWrite = false)),
        )

        val result = deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2026-06-01", null)

        verify(eventRepository, never()).setAttributeOptionComboUid(null)
        assertTrue(result.invalidCategorySelections.isEmpty())
    }

    @Test
    fun `should report the date error when an option fails both the date and the org unit`() {
        givenEventAttributeOptionCombo(
            eventDate = date(2025, 6, 1),
            orgUnitUid = "otherOrgUnitUid",
            options =
                listOf(
                    categoryOption(
                        startDate = date(2026, 1, 1),
                        orgUnits = listOf(ObjectWithUid.create("orgUnitUid")),
                    ),
                ),
        )
        givenCategoryOptionErrors()

        val result = deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-06-01", null)

        assertEquals(
            mapOf(CATEGORY_COMBO_FIELD_UID to invalidSelection(OPTION_UID to DATE_ERROR)),
            result.invalidCategorySelections,
        )
    }

    @Test
    fun `should recover an event locked by an attribute option combo that is no longer valid`() =
        runTest {
            givenEventAttributeOptionCombo(
                eventDate = date(2025, 6, 1),
                options = listOf(categoryOption(startDate = date(2026, 1, 1))),
            )
            givenCategoryOptionErrors()
            givenEditableStatus(
                EventEditableStatus.NonEditable(EventNonEditableReason.NO_CATEGORY_COMBO_ACCESS),
            )

            val selections = deValueStore.recoverInvalidAttributeOptionCombo()

            verify(eventRepository).setAttributeOptionComboUid(null)
            assertEquals(
                mapOf(CATEGORY_COMBO_FIELD_UID to invalidSelection(OPTION_UID to DATE_ERROR)),
                selections,
            )
        }

    @Test
    fun `should not recover an event that is locked for another reason`() =
        runTest {
            givenEventAttributeOptionCombo(
                eventDate = date(2025, 6, 1),
                options = listOf(categoryOption(startDate = date(2026, 1, 1))),
            )
            givenEditableStatus(EventEditableStatus.NonEditable(EventNonEditableReason.EXPIRED))

            val selections = deValueStore.recoverInvalidAttributeOptionCombo()

            verify(eventRepository, never()).setAttributeOptionComboUid(null)
            assertTrue(selections.isEmpty())
        }

    @Test
    fun `should restore the cleared attribute option combo with the date and org unit the event had`() =
        runTest {
            givenACategoryOptionValidFrom(date(2025, 12, 26), eventDate = date(2025, 12, 25))
            givenThePreviousEvent(eventDate = date(2026, 12, 9))

            deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-12-25", null)
            deValueStore.restoreClearedAttributeOptionCombo()

            verify(eventRepository).suspendSetEventDate(date(2026, 12, 9))
            verify(eventRepository).suspendSetOrganisationUnitUid("orgUnitUid")
            verify(eventRepository).suspendSetAttributeOptionComboUid(AOC_UID)
        }

    @Test
    fun `should restore the date the event had before the first change when the date changes again`() =
        runTest {
            givenACategoryOptionValidFrom(date(2025, 12, 26), eventDate = date(2025, 12, 25))
            val event = eventRepository.suspendGet()
            val changedAgain: Event =
                mock {
                    on { eventDate() } doReturn date(2025, 12, 20)
                    on { organisationUnit() } doReturn "orgUnitUid"
                }
            val previousEvent = previousEvent(date(2026, 12, 9))
            wheneverBlocking { eventRepository.suspendGet() }.doReturn(previousEvent, event, changedAgain)

            deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-12-25", null)
            deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-12-20", null)
            deValueStore.restoreClearedAttributeOptionCombo()

            verify(eventRepository).suspendSetEventDate(date(2026, 12, 9))
        }

    @Test
    fun `should restore the org unit the event had when an org unit change cleared the combo`() =
        runTest {
            givenEventAttributeOptionCombo(
                options = listOf(categoryOption(orgUnits = listOf(ObjectWithUid.create("orgUnitUid")))),
                orgUnitUid = "otherOrgUnitUid",
            )
            givenCategoryOptionErrors()
            givenThePreviousEvent(eventDate = null)

            deValueStore.save(EventRepository.EVENT_ORG_UNIT_UID, "otherOrgUnitUid", null)
            deValueStore.restoreClearedAttributeOptionCombo()

            verify(eventRepository).suspendSetOrganisationUnitUid("orgUnitUid")
            verify(eventRepository).suspendSetAttributeOptionComboUid(AOC_UID)
        }

    @Test
    fun `should not restore an attribute option combo the user replaced with a valid one`() =
        runTest {
            givenACategoryOptionValidFrom(date(2025, 12, 26), eventDate = date(2025, 12, 25))
            mockGetCategoryOptionComboUid(CATEGORY_COMBO_UID, listOf(VALID_OPTION_UID), "newAocUid")

            deValueStore.save(EventRepository.EVENT_REPORT_DATE_UID, "2025-12-25", null)
            deValueStore.save(CATEGORY_COMBO_FIELD_UID, VALID_OPTION_UID, null)
            deValueStore.restoreClearedAttributeOptionCombo()

            verify(eventRepository, never()).suspendSetAttributeOptionComboUid(any())
        }

    @Test
    fun `should not restore anything when no attribute option combo was cleared`() =
        runTest {
            deValueStore.restoreClearedAttributeOptionCombo()

            verify(eventRepository, never()).suspendSetEventDate(any())
            verify(eventRepository, never()).suspendSetAttributeOptionComboUid(any())
        }

    private fun givenACategoryOptionValidFrom(
        startDate: Date,
        eventDate: Date,
    ) {
        givenEventAttributeOptionCombo(eventDate = eventDate, options = listOf(categoryOption(startDate = startDate)))
        givenCategoryOptionErrors()
    }

    /** The event returned before the change, then the event the store already set up. */
    private suspend fun givenThePreviousEvent(eventDate: Date?) {
        val event = eventRepository.suspendGet()
        val previousEvent = previousEvent(eventDate)
        wheneverBlocking { eventRepository.suspendGet() }.doReturn(previousEvent, event)
    }

    private fun previousEvent(eventDate: Date?): Event =
        mock {
            on { attributeOptionCombo() } doReturn AOC_UID
            on { eventDate() } doReturn eventDate
            on { organisationUnit() } doReturn "orgUnitUid"
        }

    private fun givenCategoryOptionErrors() {
        whenever(
            resourceManager.getString(R.string.event_category_option_not_valid_for_date, OPTION_NAME),
        ) doReturn DATE_ERROR
        whenever(
            resourceManager.getString(R.string.category_option_not_in_org_unit, OPTION_NAME),
        ) doReturn ORG_UNIT_ERROR
    }

    private fun givenEditableStatus(status: EventEditableStatus) {
        wheneverBlocking {
            d2.eventModule().eventService().suspendGetEditableStatus("recordUid")
        } doReturn status
    }

    /**
     * An event whose attribute option combo has [options], each of them in its own category
     * "<optionUid>Category".
     */
    private fun givenEventAttributeOptionCombo(
        options: List<CategoryOption>,
        eventDate: Date? = null,
        orgUnitUid: String = "orgUnitUid",
        eventAttributeOptionComboUid: String? = AOC_UID,
    ) {
        val event: Event =
            mock {
                on { attributeOptionCombo() } doReturn eventAttributeOptionComboUid
                on { eventDate() } doReturn eventDate
                on { organisationUnit() } doReturn orgUnitUid
            }
        wheneverBlocking { eventRepository.suspendGet() } doReturn event
        val attributeOptionCombo: CategoryOptionCombo =
            mock {
                on { categoryCombo() } doReturn ObjectWithUid.create(CATEGORY_COMBO_UID)
            }
        wheneverBlocking {
            d2
                .categoryModule()
                .categoryOptionCombos()
                .uid(AOC_UID)
                .suspendGet()
        } doReturn attributeOptionCombo
        wheneverBlocking {
            d2
                .categoryModule()
                .categoryOptions()
                .withOrganisationUnits()
                .byCategoryOptionComboUid(AOC_UID)
                .suspendGet()
        } doReturn options
        val optionUids = options.map { it.uid() }
        val categories =
            optionUids.map { optionUid ->
                mock<Category> { on { uid() } doReturn categoryUid(optionUid) }
            }
        val categoryCombo: CategoryCombo = mock { on { categories() } doReturn categories }
        wheneverBlocking {
            d2
                .categoryModule()
                .categoryCombos()
                .withCategories()
                .uid(CATEGORY_COMBO_UID)
                .suspendGet()
        } doReturn categoryCombo
        options.zip(optionUids).forEach { (option, optionUid) ->
            wheneverBlocking {
                d2
                    .categoryModule()
                    .categoryOptions()
                    .byCategoryUid(categoryUid(optionUid))
                    .suspendGet()
            } doReturn listOf(option)
        }
    }

    private fun categoryUid(optionUid: String) = "${optionUid}Category"

    private fun invalidSelection(
        vararg categoryErrors: Pair<String, String>,
        validOptionUids: List<String> = emptyList(),
    ) = InvalidCategorySelection(
        categoryErrors = categoryErrors.associate { (optionUid, error) -> categoryUid(optionUid) to error },
        validOptionUids = validOptionUids,
    )

    private fun categoryOption(
        uid: String = OPTION_UID,
        name: String = OPTION_NAME,
        startDate: Date? = null,
        endDate: Date? = null,
        orgUnits: List<ObjectWithUid>? = null,
        canWrite: Boolean = true,
    ): CategoryOption =
        mock {
            on { uid() } doReturn uid
            on { displayName() } doReturn name
            on { startDate() } doReturn startDate
            on { endDate() } doReturn endDate
            on { organisationUnits() } doReturn orgUnits
            on { access() } doReturn Access(true, canWrite, DataAccess(true, canWrite))
        }

    private fun date(
        year: Int,
        month: Int,
        day: Int,
    ): Date = GregorianCalendar(year, month - 1, day).time

    private fun mockGetCategoryOptionComboUid(
        categoryComboUid: String,
        categoryOptionsUids: List<String>,
        categoryOptionComboUid: String?,
    ) {
        whenever(
            d2
                .categoryModule()
                .categoryOptionCombos()
                .byCategoryComboUid(),
        ) doReturn mock()
        whenever(
            d2
                .categoryModule()
                .categoryOptionCombos()
                .byCategoryComboUid()
                .eq(categoryComboUid),
        ) doReturn mock()
        whenever(
            d2
                .categoryModule()
                .categoryOptionCombos()
                .byCategoryComboUid()
                .eq(categoryComboUid)
                .byCategoryOptions(categoryOptionsUids),
        ) doReturn mock()
        whenever(
            d2
                .categoryModule()
                .categoryOptionCombos()
                .byCategoryComboUid()
                .eq(categoryComboUid)
                .byCategoryOptions(categoryOptionsUids)
                .one(),
        ) doReturn mock()
        whenever(
            d2
                .categoryModule()
                .categoryOptionCombos()
                .byCategoryComboUid()
                .eq(categoryComboUid)
                .byCategoryOptions(categoryOptionsUids)
                .one()
                .blockingGet(),
        ) doReturn mock()
        whenever(
            d2
                .categoryModule()
                .categoryOptionCombos()
                .byCategoryComboUid()
                .eq(categoryComboUid)
                .byCategoryOptions(categoryOptionsUids)
                .one()
                .blockingGet()
                ?.uid(),
        ) doReturn categoryOptionComboUid
    }

    private fun mockedAttribute(valueType: ValueType = ValueType.TEXT): TrackedEntityAttribute =
        TrackedEntityAttribute
            .builder()
            .uid("uid")
            .valueType(valueType)
            .build()

    private fun mockedDataElement(): DataElement =
        DataElement
            .builder()
            .uid("uid")
            .valueType(ValueType.TEXT)
            .categoryCombo(ObjectWithUid.create("categoryComboUid"))
            .build()

    private fun mockedUniqueAttribute(): TrackedEntityAttribute =
        TrackedEntityAttribute
            .builder()
            .uid("uid")
            .unique(true)
            .build()

    private fun mockedDataElementValue(): TrackedEntityDataValue =
        TrackedEntityDataValue
            .builder()
            .dataElement("uid")
            .event("recordUid")
            .value("value")
            .build()

    private fun mockedAttributeValueList(): List<TrackedEntityAttributeValue> =
        arrayListOf(
            TrackedEntityAttributeValue
                .builder()
                .trackedEntityAttribute("uid")
                .trackedEntityInstance("tei")
                .value("uniqueValue")
                .build(),
        )

    companion object {
        const val AOC_UID = "aocUid"
        const val CATEGORY_COMBO_UID = "categoryComboUid"
        const val CATEGORY_COMBO_FIELD_UID =
            "${EventRepository.EVENT_CATEGORY_COMBO_UID}-$CATEGORY_COMBO_UID"
        const val OPTION_UID = "optionUid"
        const val VALID_OPTION_UID = "validOptionUid"
        const val OPTION_NAME = "Index"
        const val DATE_ERROR = "Index is not valid for the event date"
        const val ORG_UNIT_ERROR = "Index is not available in the selected org unit"
    }
}
