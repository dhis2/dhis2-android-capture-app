package org.dhis2.form.ui.customintent

/**
 * Gson read single-quoted JSON, but kotlinx keeps the quotes as part of the value. This writes
 * every single-quoted string as a double-quoted one: `'it\'s "ok"'` becomes `"it's \"ok\""`.
 *
 * It only rewrites text and validates nothing: nulls, numbers, unquoted text and double-quoted
 * strings pass through unchanged, and the JSON parser decides whether they are valid.
 */
internal fun String.withDoubleQuotes(): String =
    buildString(length) {
        var quote: Char? = null
        var escaped = false
        for (char in this@withDoubleQuotes) {
            when {
                quote == null -> {
                    if (char == '"' || char == '\'') quote = char
                    append(if (char == '\'') '"' else char)
                }

                escaped -> {
                    escaped = false
                    if (quote != '\'' || char != '\'') append('\\')
                    append(char)
                }

                char == '\\' -> escaped = true

                char == quote -> {
                    quote = null
                    append('"')
                }

                char == '"' -> append("\\\"")

                else -> append(char)
            }
        }
    }
