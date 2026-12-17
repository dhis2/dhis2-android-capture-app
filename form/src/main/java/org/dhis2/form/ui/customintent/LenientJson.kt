package org.dhis2.form.ui.customintent

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Parses JSON as Gson's lenient reader did, so custom intent apps that relied on it keep working:
 * single-quoted and unquoted strings, `true`, `false` and `null` in any case, `=` or `=>` after a
 * name, `;` between values, `//`, `#` and `/* */` comments, a leading byte-order mark or `)]}'`
 * line, and empty array elements as null. Numbers and unquoted text are kept as their JSON text.
 *
 * @throws IllegalArgumentException when even Gson's lenient reader rejected the text.
 */
internal fun parseLenientJson(json: String): JsonElement = LenientJsonReader(json).readDocument()

private class LenientJsonReader(
    private val text: String,
) {
    private var pos = 0
    private var depth = 0

    fun readDocument(): JsonElement {
        if (text.startsWith(BYTE_ORDER_MARK)) pos++
        peek()
        if (text.startsWith(NON_EXECUTE_PREFIX, pos)) pos += NON_EXECUTE_PREFIX.length
        val value = readValue()
        // Gson checked the end of the document in strict mode: only whitespace, no comments.
        require(text.substring(pos).all { it in WHITESPACE }) { "Text after the JSON value at $pos" }
        return value
    }

    private fun readValue(): JsonElement =
        when (val char = nextNonWhitespace()) {
            '{' -> nested(::readObject)
            '[' -> nested(::readArray)
            '"', '\'' -> JsonPrimitive(readQuoted(char))
            null -> throw IllegalArgumentException("Expected a value at $pos")
            else -> {
                pos--
                readLiteral()
            }
        }

    /** Gson rejected nesting deeper than 255, which also keeps deep input from overflowing the stack. */
    private fun <T> nested(read: () -> T): T {
        require(++depth <= MAX_DEPTH) { "Nesting deeper than $MAX_DEPTH at $pos" }
        return read().also { depth-- }
    }

    private fun readObject(): JsonObject {
        val members = linkedMapOf<String, JsonElement>()
        if (peek() == '}') {
            pos++
            return JsonObject(members)
        }
        while (true) {
            val name =
                when (val char = nextNonWhitespace()) {
                    '"', '\'' -> readQuoted(char)
                    else -> {
                        if (char != null) pos--
                        readUnquoted().ifEmpty { throw IllegalArgumentException("Expected a name at $pos") }
                    }
                }
            when (nextNonWhitespace()) {
                ':' -> Unit
                '=' -> if (text.startsWith(">", pos)) pos++
                else -> throw IllegalArgumentException("Expected ':' at $pos")
            }
            members[name] = readValue()
            when (nextNonWhitespace()) {
                '}' -> return JsonObject(members)
                ',', ';' -> Unit
                else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
            }
        }
    }

    private fun readArray(): JsonArray {
        val elements = mutableListOf<JsonElement>()
        if (peek() == ']') {
            pos++
            return JsonArray(elements)
        }
        while (true) {
            elements +=
                when (peek()) {
                    ',', ';', ']' -> JsonNull
                    else -> readValue()
                }
            when (nextNonWhitespace()) {
                ']' -> return JsonArray(elements)
                ',', ';' -> Unit
                else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
            }
        }
    }

    private fun readLiteral(): JsonElement {
        val literal = readUnquoted()
        require(literal.isNotEmpty()) { "Expected a value at $pos" }
        return when {
            literal.isKeyword("true") -> JsonPrimitive(true)
            literal.isKeyword("false") -> JsonPrimitive(false)
            literal.isKeyword("null") -> JsonNull
            else -> JsonPrimitive(literal)
        }
    }

    /** Gson matched each letter of a keyword in lower or upper case, so `True` and `NULL` count. */
    private fun String.isKeyword(keyword: String): Boolean =
        length == keyword.length && indices.all { this[it] == keyword[it] || this[it] == keyword[it].uppercaseChar() }

    private fun readUnquoted(): String {
        val start = pos
        while (pos < text.length && text[pos] !in LITERAL_ENDS) pos++
        return text.substring(start, pos)
    }

    private fun readQuoted(quote: Char): String =
        buildString {
            while (true) {
                require(pos < text.length) { "Unterminated string" }
                when (val char = text[pos++]) {
                    quote -> return@buildString
                    '\\' -> append(readEscaped())
                    else -> append(char)
                }
            }
        }

    private fun readEscaped(): Char {
        require(pos < text.length) { "Unterminated escape" }
        return when (val char = text[pos++]) {
            'u' -> {
                val hex = text.substring(pos, minOf(pos + 4, text.length))
                require(hex.length == 4 && hex.all { it in HEX_DIGITS }) { "Malformed unicode escape at $pos" }
                pos += 4
                hex.toInt(16).toChar()
            }

            't' -> '\t'
            'b' -> '\b'
            'n' -> '\n'
            'r' -> '\r'
            'f' -> '\u000c'
            '\n', '\'', '"', '\\', '/' -> char
            else -> throw IllegalArgumentException("Invalid escape '\\$char' at $pos")
        }
    }

    /** The next character that is not whitespace, left unread; null at the end of the text. */
    private fun peek(): Char? = nextNonWhitespace()?.also { pos-- }

    /** Reads the next character that is not whitespace or part of a comment; null at the end. */
    private fun nextNonWhitespace(): Char? {
        while (pos < text.length) {
            val char = text[pos++]
            when {
                char in WHITESPACE -> Unit
                char == '#' || char == '/' && text.startsWith("/", pos) -> skipLine()
                char == '/' && text.startsWith("*", pos) -> {
                    val end = text.indexOf("*/", pos + 1)
                    require(end >= 0) { "Unterminated comment" }
                    pos = end + 2
                }

                else -> return char
            }
        }
        return null
    }

    private fun skipLine() {
        while (pos < text.length) {
            val char = text[pos++]
            if (char == '\n' || char == '\r') return
        }
    }

    private companion object {
        const val BYTE_ORDER_MARK = '\ufeff'
        const val MAX_DEPTH = 255
        const val WHITESPACE = " \n\r\t"
        const val NON_EXECUTE_PREFIX = ")]}'\n"
        const val LITERAL_ENDS = "/\\;#={}[]:, \t\u000c\r\n"
        const val HEX_DIGITS = "0123456789abcdefABCDEF"
    }
}
