package org.dhis2.mobile.commons.providers

import org.dhis2.mobile.commons.serialization.appJson

/** Stores [objectToSave] as JSON under [key]. */
inline fun <reified T> PreferenceProvider.saveAsJson(
    key: String,
    objectToSave: T,
) {
    setValue(key, appJson.encodeToString(objectToSave))
}

/** Reads the JSON stored under [key], or [default] when nothing is stored. */
inline fun <reified T> PreferenceProvider.getObjectFromJson(
    key: String,
    default: T,
): T = getString(key, null)?.let { appJson.decodeFromString<T>(it) } ?: default
