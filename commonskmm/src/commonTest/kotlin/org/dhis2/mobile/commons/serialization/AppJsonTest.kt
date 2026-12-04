package org.dhis2.mobile.commons.serialization

import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Pins the Gson-compatible conventions of [appJson], so JSON written by Gson (stored on devices
 * or produced by older app versions) keeps being read and written the same way.
 */
class AppJsonTest {
    @Serializable
    private data class WithDefault(
        val name: String,
        val isSelected: Boolean = false,
    )

    @Serializable
    private data class WithNullable(
        val name: String,
        val code: String?,
    )

    @Serializable
    private data class WithNonNullDefault(
        val name: String,
        val total: Int = 10,
    )

    @Serializable
    private data class WithBytes(
        val ciphertext: ByteArray,
    )

    @Serializable
    private enum class FilterType { ALL, SELECTION }

    @Test
    fun encodesPropertiesThatHaveTheirDefaultValue() {
        assertEquals(
            """{"name":"a","isSelected":false}""",
            appJson.encodeToString(WithDefault("a")),
        )
    }

    @Test
    fun leavesOutNullProperties() {
        assertEquals(
            """{"name":"a"}""",
            appJson.encodeToString(WithNullable("a", null)),
        )
    }

    @Test
    fun decodesAMissingNullableFieldAsNull() {
        val decoded = appJson.decodeFromString<WithNullable>("""{"name":"a"}""")

        assertNull(decoded.code)
    }

    @Test
    fun ignoresUnknownKeys() {
        val decoded = appJson.decodeFromString<WithNullable>("""{"name":"a","code":"b","extra":1}""")

        assertEquals(WithNullable("a", "b"), decoded)
    }

    @Test
    fun decodesUnquotedStrings() {
        assertEquals(
            listOf("TODAY", "LAST_WEEK"),
            appJson.decodeFromString<List<String>>("[TODAY,LAST_WEEK]"),
        )
    }

    @Test
    fun decodesNullForANonNullPropertyAsItsDefault() {
        val decoded = appJson.decodeFromString<WithNonNullDefault>("""{"name":"a","total":null}""")

        assertEquals(WithNonNullDefault("a", 10), decoded)
    }

    @Test
    fun writesIntMapKeysAsStrings() {
        val map = mapOf(0 to "a", 1 to "b")

        val encoded = appJson.encodeToString(map)

        assertEquals("""{"0":"a","1":"b"}""", encoded)
        assertEquals(map, appJson.decodeFromString<Map<Int, String>>(encoded))
    }

    @Test
    fun writesByteArraysAsSignedNumbers() {
        val bytes = byteArrayOf(-1, 2, 127, -128)

        val encoded = appJson.encodeToString(WithBytes(bytes))

        assertEquals("""{"ciphertext":[-1,2,127,-128]}""", encoded)
        assertContentEquals(bytes, appJson.decodeFromString<WithBytes>(encoded).ciphertext)
    }

    @Test
    fun writesEnumsByName() {
        assertEquals("\"SELECTION\"", appJson.encodeToString(FilterType.SELECTION))
        assertEquals(FilterType.ALL, appJson.decodeFromString<FilterType>("\"ALL\""))
    }

    /** The analytics org unit filter type is stored as the bare enum name, with no quotes. */
    @Test
    fun decodesAnUnquotedTopLevelEnumName() {
        assertEquals(FilterType.ALL, appJson.decodeFromString<FilterType>("ALL"))
    }
}
