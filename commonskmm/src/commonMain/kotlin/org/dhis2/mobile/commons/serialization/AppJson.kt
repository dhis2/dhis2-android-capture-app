package org.dhis2.mobile.commons.serialization

import kotlinx.serialization.json.Json

/**
 * The app's shared [Json] instance, configured to read and write JSON the way Gson did, so data
 * already stored on devices or produced by older app versions stays compatible:
 * - properties with their default value are written ([Json.configuration] `encodeDefaults`);
 * - null properties are left out, and a missing nullable field decodes as `null` (`explicitNulls`);
 * - unknown keys are ignored and unquoted strings are accepted (`ignoreUnknownKeys`, `isLenient`);
 * - a `null` for a non-null property with a default decodes as that default (`coerceInputValues`).
 */
val appJson: Json =
    Json {
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }
