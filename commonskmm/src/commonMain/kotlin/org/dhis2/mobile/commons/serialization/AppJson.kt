package org.dhis2.mobile.commons.serialization

import kotlinx.serialization.json.Json

/**
 * The app's shared [Json] instance, configured to stay close to Gson, so data already stored on
 * devices or produced by older app versions stays readable:
 * - properties with their default value are written ([Json.configuration] `encodeDefaults`);
 * - null properties are left out, and a missing nullable field decodes as `null` (`explicitNulls`);
 * - unknown keys are ignored and unquoted strings are accepted (`ignoreUnknownKeys`, `isLenient`);
 * - a `null` for a non-null property with a default decodes as that default (`coerceInputValues`).
 *
 * Where Gson returns `null` or leaves a field empty, it throws a `SerializationException`, so a
 * call site that relied on Gson's behaviour must handle these cases itself:
 * - an unknown enum name, outside an object property with a default;
 * - an empty string as input;
 * - a missing non-null field without a default.
 *
 * It also writes differently from Gson: no HTML escaping of `<`, `>`, `&`, `=` and `'`.
 */
val appJson: Json =
    Json {
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }
