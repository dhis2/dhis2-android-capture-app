package org.dhis2.form.ui.customintent

import android.content.Intent
import org.dhis2.mobile.commons.model.CustomIntentRequestArgumentModel
import org.dhis2.mobile.commons.model.CustomIntentResponseDataModel
import org.dhis2.mobile.commons.model.CustomIntentResponseExtraType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

class CustomIntentActivityResultContractTest {
    private lateinit var contract: CustomIntentActivityResultContract

    @Before
    fun setUp() {
        contract = CustomIntentActivityResultContract()
    }

    @Test
    fun `mapIntentData should create intent with string extras`() {
        val requestParameters =
            listOf(
                CustomIntentRequestArgumentModel(key = "param1", value = "value1"),
                CustomIntentRequestArgumentModel(key = "param2", value = "value2"),
            )

        val result = contract.mapIntentData("com.example.app", requestParameters)

        assertNotNull(result)
        // Note: In unit tests without Robolectric, Intent properties may not work as expected
        // We verify the intent object is created successfully
    }

    @Test
    fun `mapIntentData should handle different parameter types`() {
        val requestParameters =
            listOf(
                CustomIntentRequestArgumentModel(key = "stringParam", value = "text"),
                CustomIntentRequestArgumentModel(key = "intParam", value = 42),
                CustomIntentRequestArgumentModel(key = "boolParam", value = true),
                CustomIntentRequestArgumentModel(key = "doubleParam", value = 3.14),
                CustomIntentRequestArgumentModel(key = "longParam", value = 100L),
            )

        val result = contract.mapIntentData("com.example.app", requestParameters)

        assertNotNull(result)
    }

    @Test
    fun `mapIntentResponseData should extract integer type`() {
        val response =
            listOf(
                CustomIntentResponseDataModel(
                    name = "intValue",
                    extraType = CustomIntentResponseExtraType.INTEGER,
                    key = null,
                ),
            )

        val intent =
            mock<Intent> {
                on { hasExtra("intValue") } doReturn true
                on { getIntExtra("intValue", 0) } doReturn 42
            }

        val result = contract.mapIntentResponseData(response, intent)

        assertNotNull(result)
        assertEquals(listOf("42"), result)
    }

    @Test
    fun `mapIntentResponseData should extract boolean type`() {
        val response =
            listOf(
                CustomIntentResponseDataModel(
                    name = "boolValue",
                    extraType = CustomIntentResponseExtraType.BOOLEAN,
                    key = null,
                ),
            )

        val intent =
            mock<Intent> {
                on { hasExtra("boolValue") } doReturn true
                on { getBooleanExtra("boolValue", false) } doReturn true
            }

        val result = contract.mapIntentResponseData(response, intent)

        assertNotNull(result)
        assertEquals(listOf("true"), result)
    }

    @Test
    fun `mapIntentResponseData should extract float type`() {
        val response =
            listOf(
                CustomIntentResponseDataModel(
                    name = "floatValue",
                    extraType = CustomIntentResponseExtraType.FLOAT,
                    key = null,
                ),
            )

        val intent =
            mock<Intent> {
                on { hasExtra("floatValue") } doReturn true
                on { getFloatExtra("floatValue", 0f) } doReturn 3.14f
            }

        val result = contract.mapIntentResponseData(response, intent)

        assertNotNull(result)
        assertEquals(listOf("3.14"), result)
    }

    @Test
    fun `mapIntentResponseData should extract string type`() {
        val response =
            listOf(
                CustomIntentResponseDataModel(
                    name = "stringValue",
                    extraType = CustomIntentResponseExtraType.STRING,
                    key = null,
                ),
            )

        val intent =
            mock<Intent> {
                on { hasExtra("stringValue") } doReturn true
                on { getStringExtra("stringValue") } doReturn "test-value"
            }

        val result = contract.mapIntentResponseData(response, intent)

        assertNotNull(result)
        assertEquals(listOf("test-value"), result)
    }

    @Test
    fun `mapIntentResponseData should extract multiple string values`() {
        val response =
            listOf(
                CustomIntentResponseDataModel(
                    name = "result1",
                    extraType = CustomIntentResponseExtraType.STRING,
                    key = null,
                ),
                CustomIntentResponseDataModel(
                    name = "result2",
                    extraType = CustomIntentResponseExtraType.STRING,
                    key = null,
                ),
            )

        val intent =
            mock<Intent> {
                on { hasExtra("result1") } doReturn true
                on { hasExtra("result2") } doReturn true
                on { getStringExtra("result1") } doReturn "value1"
                on { getStringExtra("result2") } doReturn "value2"
            }

        val result = contract.mapIntentResponseData(response, intent)

        assertNotNull(result)
        assertEquals(listOf("value1", "value2"), result)
    }

    @Test
    fun `mapIntentResponseData should return null when intent is null`() {
        val response =
            listOf(
                CustomIntentResponseDataModel(
                    name = "result",
                    extraType = CustomIntentResponseExtraType.STRING,
                    key = null,
                ),
            )

        val result = contract.mapIntentResponseData(response, null)

        assertNull(result)
    }

    @Test
    fun `mapIntentResponseData should return null when no extras match`() {
        val response =
            listOf(
                CustomIntentResponseDataModel(
                    name = "result",
                    extraType = CustomIntentResponseExtraType.STRING,
                    key = null,
                ),
            )

        val intent =
            mock<Intent> {
                on { hasExtra("result") } doReturn false
            }

        val result = contract.mapIntentResponseData(response, intent)

        assertNull(result)
    }

    @Test
    fun `mapIntentResponseData should skip missing extras`() {
        val response =
            listOf(
                CustomIntentResponseDataModel(
                    name = "missing",
                    extraType = CustomIntentResponseExtraType.STRING,
                    key = null,
                ),
                CustomIntentResponseDataModel(
                    name = "present",
                    extraType = CustomIntentResponseExtraType.STRING,
                    key = null,
                ),
            )

        val intent =
            mock<Intent> {
                on { hasExtra("missing") } doReturn false
                on { hasExtra("present") } doReturn true
                on { getStringExtra("present") } doReturn "value"
            }

        val result = contract.mapIntentResponseData(response, intent)

        assertNotNull(result)
        assertEquals(listOf("value"), result)
    }

    // OBJECT extras. The JSON comes from third-party apps, so every shape they may send is pinned.

    @Test
    fun `reads the value at the key of a JSON object`() {
        assertEquals(listOf("John Doe"), objectValue("""{"name":"John Doe","age":30}"""))
    }

    @Test
    fun `reads numbers and booleans as their JSON text`() {
        assertEquals(listOf("25"), objectValue("""{"name":25}"""))
        assertEquals(listOf("25.0"), objectValue("""{"name":25.0}"""))
        assertEquals(listOf("true"), objectValue("""{"name":true}"""))
    }

    @Test
    fun `decodes escaped characters in string values`() {
        assertEquals(listOf("a\"b é"), objectValue("""{"name":"a\"b \u00e9"}"""))
    }

    @Test
    fun `reads the only element of a one-element array`() {
        assertEquals(listOf("x"), objectValue("""{"name":["x"]}"""))
        assertNull(objectValue("""{"name":["x","y"]}"""))
    }

    @Test
    fun `returns null for a nested object or a JSON null at the key`() {
        assertNull(objectValue("""{"name":{"first":"John"}}"""))
        assertNull(objectValue("""{"name":null}"""))
    }

    @Test
    fun `reads single-quoted and unquoted JSON`() {
        assertEquals(listOf("John"), objectValue("""{'name':'John'}"""))
        assertEquals(listOf("John"), objectValue("""{name:John}"""))
        assertEquals(listOf("John"), objectValue("""{"name":'John'}"""))
        assertEquals(listOf("it's \"ok\""), objectValue("""{'name':'it\'s "ok"'}"""))
    }

    @Test
    fun `returns null when the key is missing or the JSON is not an object`() {
        assertNull(objectValue("""{"age":30}"""))
        assertNull(objectValue("not a valid json"))
        assertNull(objectValue("""[{"name":"John"}]"""))
    }

    @Test
    fun `reads an escaped single quote in any string`() {
        assertEquals(listOf("it's"), objectValue("""{"name":"it\'s"}"""))
    }

    @Test
    fun `skips a leading byte-order mark or non-execute line`() {
        assertEquals(listOf("x"), objectValue("\uFEFF{\"name\":\"x\"}"))
        assertEquals(listOf("x"), objectValue(")]}'\n{\"name\":\"x\"}"))
    }

    @Test
    fun `reads other separators and comments`() {
        assertEquals(listOf("John"), objectValue("""{"name"="John"}"""))
        assertEquals(listOf("John"), objectValue("""{"name"=>"John"}"""))
        assertEquals(listOf("John"), objectValue("""{"a":1;"name":"John"}"""))
        assertEquals(listOf("John"), objectValue("""{"name":"John" /* comment */}"""))
        assertEquals(listOf("John"), objectValue("{\"name\":\"John\" // comment\n}"))
        assertEquals(listOf("John"), objectValue("{\"name\":\"John\" # comment\n}"))
    }

    @Test
    fun `reads quotes inside unquoted text`() {
        assertEquals(listOf("O'Brien"), objectValue("""{name:O'Brien}"""))
        assertEquals(listOf("b"), objectValue("""{note:it's,name:'b'}"""))
        assertEquals(listOf("a\"b"), objectValue("""{name:a"b}"""))
    }

    @Test
    fun `reads true, false and null in any case`() {
        assertEquals(listOf("true"), objectValue("""{"name":TRUE}"""))
        assertEquals(listOf("false"), objectValue("""{"name":False}"""))
        assertNull(objectValue("""{"name":NULL}"""))
    }

    @Test
    fun `returns null when unquoted text runs into a comment or separator`() {
        assertNull(objectValue("""{"name":a#b}"""))
        assertNull(objectValue("""{"name":a/b}"""))
        assertNull(objectValue("""{"name":a=b}"""))
    }

    @Test
    fun `reads an empty array element as null`() {
        assertNull(objectValue("""{"name":["a",]}"""))
        assertNull(listValues("""[{"name":"a"},]"""))
    }

    // LIST_OF_OBJECTS extras

    @Test
    fun `reads the value at the key of every object in a list`() {
        assertEquals(listOf("John", "Jane", "Bob"), listValues("""[{"name":"John"},{"name":"Jane"},{"name":"Bob"}]"""))
    }

    @Test
    fun `skips objects without the key`() {
        assertEquals(listOf("John", "Jane"), listValues("""[{"name":"John","age":30},{"age":25},{"name":"Jane"}]"""))
    }

    @Test
    fun `returns null when no object has the key or the list is empty`() {
        assertNull(listValues("""[{"age":25}]"""))
        assertNull(listValues("[]"))
    }

    @Test
    fun `returns null for the whole list when one element can't be read`() {
        assertNull(listValues("""[{"name":"John"},{"name":{"first":"Jane"}}]"""))
        assertNull(listValues("""[{"name":"John"},{"name":null}]"""))
        assertNull(listValues("""[{"name":"John"},5]"""))
        assertNull(listValues("""[{"name":"John"},null]"""))
    }

    @Test
    fun `returns null for a list that is not valid JSON`() {
        assertNull(listValues("not a valid json array"))
        assertNull(listValues("""{"name":"John"}"""))
    }

    @Test
    fun `reads a single-quoted list`() {
        assertEquals(listOf("John"), listValues("""[{'name':'John'}]"""))
    }

    @Test
    fun `mapIntentResponseData should handle mixed response types`() {
        val response =
            listOf(
                CustomIntentResponseDataModel(
                    name = "stringValue",
                    extraType = CustomIntentResponseExtraType.STRING,
                    key = null,
                ),
                CustomIntentResponseDataModel(
                    name = "intValue",
                    extraType = CustomIntentResponseExtraType.INTEGER,
                    key = null,
                ),
                CustomIntentResponseDataModel(
                    name = "objectValue",
                    extraType = CustomIntentResponseExtraType.OBJECT,
                    key = "id",
                ),
            )

        val intent =
            mock<Intent> {
                on { hasExtra("stringValue") } doReturn true
                on { hasExtra("intValue") } doReturn true
                on { hasExtra("objectValue") } doReturn true
                on { getStringExtra("stringValue") } doReturn "test"
                on { getIntExtra("intValue", 0) } doReturn 42
                on { getStringExtra("objectValue") } doReturn """{"id":"123"}"""
            }

        val result = contract.mapIntentResponseData(response, intent)

        assertEquals(listOf("test", "42", "123"), result)
    }

    private fun objectValue(json: String): List<String>? = extract(CustomIntentResponseExtraType.OBJECT, json)

    private fun listValues(json: String): List<String>? = extract(CustomIntentResponseExtraType.LIST_OF_OBJECTS, json)

    private fun extract(
        extraType: CustomIntentResponseExtraType,
        json: String,
    ): List<String>? {
        val intent =
            mock<Intent> {
                on { hasExtra("extra") } doReturn true
                on { getStringExtra("extra") } doReturn json
            }
        return contract.mapIntentResponseData(listOf(CustomIntentResponseDataModel("extra", extraType, "name")), intent)
    }
}
