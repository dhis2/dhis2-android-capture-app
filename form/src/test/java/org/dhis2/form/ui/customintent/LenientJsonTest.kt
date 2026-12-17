package org.dhis2.form.ui.customintent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LenientJsonTest {
    @Test
    fun `reads standard JSON`() {
        val json = """{"name":"John","tags":["a","b"],"child":{"ok":true,"no":false},"none":null,"empty":[]}"""

        assertEquals(Json.parseToJsonElement(json), parseLenientJson(json))
    }

    @Test
    fun `keeps numbers and unquoted text as their text`() {
        val json = parseLenientJson("""{"a":25,"b":-2.50e3,"c":007,d:O'Brien,e:a"b}""").jsonObject

        assertEquals(listOf("25", "-2.50e3", "007", "O'Brien", "a\"b"), json.values.map { it.jsonPrimitive.content })
        assertEquals(listOf("a", "b", "c", "d", "e"), json.keys.toList())
    }

    @Test
    fun `decodes escapes in double- and single-quoted strings`() {
        val expected = "\u00e9\n\t\b\u000c\r/\\\"'"

        assertEquals(JsonPrimitive(expected), parseLenientJson(""""\u00e9\n\t\b\f\r\/\\\"\'""""))
        assertEquals(JsonPrimitive(expected), parseLenientJson("""'\u00E9\n\t\b\f\r\/\\\"\''"""))
        assertEquals(JsonPrimitive("say \"hi\""), parseLenientJson("""'say "hi"'"""))
        assertEquals(JsonPrimitive("it's"), parseLenientJson(""""it's""""))
    }

    @Test
    fun `reads single-quoted names and values`() {
        assertEquals(Json.parseToJsonElement("""{"name":"John"}"""), parseLenientJson("""{'name':'John'}"""))
    }

    @Test
    fun `reads true, false and null in any case, but not as names`() {
        val json = parseLenientJson("""{a:TRUE,b:False,c:nULL,d:truex,true:1}""").jsonObject

        assertEquals(JsonPrimitive(true), json["a"])
        assertEquals(JsonPrimitive(false), json["b"])
        assertEquals(JsonNull, json["c"])
        assertEquals(JsonPrimitive("truex"), json["d"])
        assertEquals("1", json["true"]?.jsonPrimitive?.content)
    }

    @Test
    fun `reads equals signs and semicolons as separators`() {
        val expected = Json.parseToJsonElement("""{"a":"1","b":"2","c":["x","y"]}""")

        assertEquals(expected, parseLenientJson("""{"a"="1";"b"=>"2","c":["x";"y"]}"""))
    }

    @Test
    fun `skips comments`() {
        val json = "/* start */ # hash\n// slashes\n{\"a\" /* in */ :\"1\" // end of line\n}"

        assertEquals(Json.parseToJsonElement("""{"a":"1"}"""), parseLenientJson(json))
    }

    @Test
    fun `skips a leading byte-order mark and non-execute line`() {
        assertEquals(JsonPrimitive("x"), parseLenientJson("\uFEFF'x'"))
        assertEquals(JsonPrimitive("x"), parseLenientJson(" )]}'\n'x'"))
    }

    @Test
    fun `reads empty array elements as null`() {
        assertEquals(JsonArray(emptyList()), parseLenientJson("[]"))
        assertEquals(JsonArray(listOf(JsonNull, JsonNull)), parseLenientJson("[,]"))
        assertEquals(listOf(JsonNull, JsonPrimitive("1"), JsonNull), parseLenientJson("[;'1',]").jsonArray)
    }

    @Test
    fun `keeps the last value of a duplicated name`() {
        assertEquals(JsonObject(mapOf("a" to JsonPrimitive("2"))), parseLenientJson("{a:'1',a:'2'}"))
    }

    @Test
    fun `rejects what Gson rejected`() {
        listOf(
            "",
            " // only a comment",
            "{",
            """{"a":1,}""",
            """{"a" 1}""",
            """{"a":}""",
            """{"a":1}x""",
            """{"a":1} // comment after the document""",
            """{"a":a/b}""",
            "[1 2]",
            """"open""",
            """"\x"""",
            """"\u12G4"""",
            """"\u12"""",
            "/* open",
            "/",
            "\u000c",
        ).forEach { json ->
            assertThrows(json, IllegalArgumentException::class.java) { parseLenientJson(json) }
        }
    }
}
