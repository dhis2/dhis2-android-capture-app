package org.dhis2.mobile.extension.web.customform

import androidx.webkit.JavaScriptReplyProxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.dhis2.mobile.extension.host.model.DataSetInstanceRef
import org.dhis2.mobile.extension.web.api.ApiRequest
import org.dhis2.mobile.extension.web.api.ApiResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class CustomFormSessionTest {
    private val apiCalls = mutableListOf<ApiRequest>()
    private var rendered = 0
    private val scriptErrors = mutableListOf<String>()
    private val page: JavaScriptReplyProxy = mock()
    private val saved = mutableListOf<Pair<CustomFormFieldId, String?>>()
    private val opened = mutableListOf<CustomFormFieldId>()
    private val openedOrders = mutableListOf<List<CustomFormFieldId>>()

    private val instance = DataSetInstanceRef("TuL8IOPzpHh", "202610", "DiszpKrYNg8", "HllvX50cXC0")
    private val form =
        CustomFormData(
            html = "<h2>EPI Stock</h2>",
            dataElements =
                listOf(
                    CustomFormDataElement("t99PL3gUxIl", "BCG doses", "INTEGER_ZERO_OR_POSITIVE", emptyList()),
                    CustomFormDataElement("vaccine0001", "Vaccine", "TEXT", listOf(CustomFormOption("BCG", "BCG vaccine"))),
                ),
            values = mapOf(CustomFormFieldId("t99PL3gUxIl", "HllvX50cXC0") to "12"),
            indicators = mapOf("Uvn6LCg7dVU" to "4.0"),
            displayValues = mapOf(CustomFormFieldId("vaccine0001", "HllvX50cXC0") to "BCG vaccine"),
            style = "COMPACT",
        )

    private fun session(
        scope: CoroutineScope,
        saveResult: Result<Map<String, String>> = Result.success(mapOf("Uvn6LCg7dVU" to "5.0")),
    ) = CustomFormSession(
        instance = instance,
        load = { Result.success(form) },
        save = { field, value ->
            saved += field to value
            saveResult
        },
        answerApi = { request ->
            apiCalls += request
            ApiResponse(501, "{}")
        },
        scope = scope,
        onRendered = { rendered++ },
        onScriptError = { scriptErrors += it },
        openInput = { field, order ->
            opened += field
            openedOrders += order
        },
    )

    private fun sent(): JsonObject {
        val captor = argumentCaptor<String>()
        verify(page, atLeastOnce()).postMessage(captor.capture())
        return Json.parseToJsonElement(captor.lastValue).jsonObject
    }

    @Test
    fun `answers ready with the form, its context, metadata, values and indicators`() =
        runTest(UnconfinedTestDispatcher()) {
            val session = session(this)
            session.updateEditable(true)

            session.onMessage("""{"type":"ready"}""", isMainFrame = true, replyProxy = page)

            val message = sent()
            assertEquals("form", message["type"]!!.jsonPrimitive.content)
            assertEquals("<h2>EPI Stock</h2>", message["html"]!!.jsonPrimitive.content)
            assertEquals("TuL8IOPzpHh", message["context"]!!.jsonObject["dataSet"]!!.jsonPrimitive.content)
            assertEquals("202610", message["context"]!!.jsonObject["period"]!!.jsonPrimitive.content)
            assertEquals("12", message["values"]!!.jsonObject["t99PL3gUxIl-HllvX50cXC0"]!!.jsonPrimitive.content)
            assertEquals("4.0", message["indicators"]!!.jsonObject["Uvn6LCg7dVU"]!!.jsonPrimitive.content)
            val vaccine = message["dataElements"]!!.jsonObject["vaccine0001"]!!.jsonObject
            assertEquals("TEXT", vaccine["valueType"]!!.jsonPrimitive.content)
            assertEquals(
                "BCG",
                vaccine["options"]!!
                    .jsonArray[0]
                    .jsonObject["code"]!!
                    .jsonPrimitive.content,
            )
            assertTrue(message["editable"]!!.jsonPrimitive.boolean)
        }

    @Test
    fun `sends the text each value shows, where it differs from the stored value`() =
        runTest(UnconfinedTestDispatcher()) {
            val session = session(this)
            session.onMessage("""{"type":"ready"}""", isMainFrame = true, replyProxy = page)

            assertEquals("BCG vaccine", sent()["displayValues"]!!.jsonObject["vaccine0001-HllvX50cXC0"]!!.jsonPrimitive.content)
        }

    @Test
    fun `sends the form's display density`() =
        runTest(UnconfinedTestDispatcher()) {
            session(this).onMessage("""{"type":"ready"}""", isMainFrame = true, replyProxy = page)

            assertEquals("COMPACT", sent()["style"]!!.jsonPrimitive.content)
        }

    @Test
    fun `asks the app to open its input for a field of the form`() =
        runTest(UnconfinedTestDispatcher()) {
            val session = session(this)
            session.onMessage("""{"type":"ready"}""", isMainFrame = true, replyProxy = page)

            session.onMessage(
                """{"type":"openInput","dataElement":"vaccine0001","categoryOptionCombo":"HllvX50cXC0"}""",
                isMainFrame = true,
                replyProxy = page,
            )
            session.onMessage(
                """{"type":"openInput","dataElement":"notInTheSet","categoryOptionCombo":"HllvX50cXC0"}""",
                isMainFrame = true,
                replyProxy = page,
            )

            assertEquals(listOf(CustomFormFieldId("vaccine0001", "HllvX50cXC0")), opened)
        }

    @Test
    fun `passes on the form's field order, without fields outside the data set`() =
        runTest(UnconfinedTestDispatcher()) {
            val session = session(this)
            session.onMessage("""{"type":"ready"}""", isMainFrame = true, replyProxy = page)

            session.onMessage(
                """{"type":"openInput","dataElement":"vaccine0001","categoryOptionCombo":"HllvX50cXC0",""" +
                    """"order":[["t99PL3gUxIl","HllvX50cXC0"],["notInTheSet","HllvX50cXC0"],["vaccine0001","HllvX50cXC0"]]}""",
                isMainFrame = true,
                replyProxy = page,
            )

            assertEquals(
                listOf(CustomFormFieldId("t99PL3gUxIl", "HllvX50cXC0"), CustomFormFieldId("vaccine0001", "HllvX50cXC0")),
                openedOrders.single(),
            )
        }

    @Test
    fun `sends the values again, without the form, after the app saved one`() =
        runTest(UnconfinedTestDispatcher()) {
            val session = session(this)
            session.onMessage("""{"type":"ready"}""", isMainFrame = true, replyProxy = page)

            session.refreshValues()

            val message = sent()
            assertEquals("values", message["type"]!!.jsonPrimitive.content)
            assertEquals("12", message["values"]!!.jsonObject["t99PL3gUxIl-HllvX50cXC0"]!!.jsonPrimitive.content)
            assertEquals("BCG vaccine", message["displayValues"]!!.jsonObject["vaccine0001-HllvX50cXC0"]!!.jsonPrimitive.content)
            assertEquals("4.0", message["indicators"]!!.jsonObject["Uvn6LCg7dVU"]!!.jsonPrimitive.content)
            assertFalse(message.containsKey("html"))
        }

    @Test
    fun `saves a value and replies with the recalculated indicators`() =
        runTest(UnconfinedTestDispatcher()) {
            val session = session(this)
            session.onMessage("""{"type":"ready"}""", isMainFrame = true, replyProxy = page)

            session.onMessage(
                """{"type":"setValue","id":3,"dataElement":"t99PL3gUxIl","categoryOptionCombo":"HllvX50cXC0","value":"15"}""",
                isMainFrame = true,
                replyProxy = page,
            )

            assertEquals(listOf(CustomFormFieldId("t99PL3gUxIl", "HllvX50cXC0") to "15"), saved)
            val reply = sent()
            assertEquals("saved", reply["type"]!!.jsonPrimitive.content)
            assertEquals(3, reply["id"]!!.jsonPrimitive.int)
            assertTrue(reply["ok"]!!.jsonPrimitive.boolean)
            assertEquals("5.0", reply["indicators"]!!.jsonObject["Uvn6LCg7dVU"]!!.jsonPrimitive.content)
        }

    @Test
    fun `an empty value clears the field`() =
        runTest(UnconfinedTestDispatcher()) {
            val session = session(this)
            session.onMessage("""{"type":"ready"}""", isMainFrame = true, replyProxy = page)

            session.onMessage(
                """{"type":"setValue","id":4,"dataElement":"t99PL3gUxIl","categoryOptionCombo":"HllvX50cXC0","value":""}""",
                isMainFrame = true,
                replyProxy = page,
            )

            assertEquals(listOf(CustomFormFieldId("t99PL3gUxIl", "HllvX50cXC0") to null), saved)
        }

    @Test
    fun `a rejected value is reported back to the form`() =
        runTest(UnconfinedTestDispatcher()) {
            val session = session(this, saveResult = Result.failure(IllegalArgumentException("Not a positive integer")))
            session.onMessage("""{"type":"ready"}""", isMainFrame = true, replyProxy = page)

            session.onMessage(
                """{"type":"setValue","id":5,"dataElement":"t99PL3gUxIl","categoryOptionCombo":"HllvX50cXC0","value":"-1"}""",
                isMainFrame = true,
                replyProxy = page,
            )

            val reply = sent()
            assertFalse(reply["ok"]!!.jsonPrimitive.boolean)
            assertEquals("Not a positive integer", reply["error"]!!.jsonPrimitive.content)
        }

    @Test
    fun `refuses to write a data element that is not in the data set`() =
        runTest(UnconfinedTestDispatcher()) {
            val session = session(this)
            session.onMessage("""{"type":"ready"}""", isMainFrame = true, replyProxy = page)

            session.onMessage(
                """{"type":"setValue","id":6,"dataElement":"otherDE0001","categoryOptionCombo":"HllvX50cXC0","value":"1"}""",
                isMainFrame = true,
                replyProxy = page,
            )

            assertTrue(saved.isEmpty())
            assertFalse(sent()["ok"]!!.jsonPrimitive.boolean)
        }

    @Test
    fun `answers the form's own api calls with what the content type allows`() =
        runTest(UnconfinedTestDispatcher()) {
            session(this).onMessage("""{"type":"api","id":9,"method":"GET","url":"/api/me"}""", isMainFrame = true, replyProxy = page)

            assertEquals(listOf(ApiRequest("GET", "/api/me", null)), apiCalls)
            val reply = sent()
            assertEquals("api", reply["type"]!!.jsonPrimitive.content)
            assertEquals(501, reply["status"]!!.jsonPrimitive.int)
        }

    @Test
    fun `tells the renderer when the form finished loading`() =
        runTest(UnconfinedTestDispatcher()) {
            session(this).onMessage("""{"type":"rendered"}""", isMainFrame = true, replyProxy = page)

            assertEquals(1, rendered)
        }

    @Test
    fun `a script error is reported and nothing else happens`() =
        runTest(UnconfinedTestDispatcher()) {
            session(this).onMessage("""{"type":"scriptError","message":"x is not defined"}""", isMainFrame = true, replyProxy = page)

            assertEquals(listOf("x is not defined"), scriptErrors)
            assertTrue(saved.isEmpty())
        }

    @Test
    fun `a reload sends the form again`() =
        runTest(UnconfinedTestDispatcher()) {
            val session = session(this)
            session.onMessage("""{"type":"ready"}""", isMainFrame = true, replyProxy = page)

            session.reload()

            val captor = argumentCaptor<String>()
            verify(page, atLeastOnce()).postMessage(captor.capture())
            assertEquals(
                2,
                captor.allValues.count {
                    Json
                        .parseToJsonElement(it)
                        .jsonObject["type"]!!
                        .jsonPrimitive.content == "form"
                },
            )
        }
}
