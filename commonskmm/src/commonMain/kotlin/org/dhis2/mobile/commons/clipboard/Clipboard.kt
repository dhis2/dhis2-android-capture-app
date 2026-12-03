package org.dhis2.mobile.commons.clipboard

import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard

/** Label of clips copied by the app when the caller gives none. Only Android uses it. */
const val DEFAULT_CLIP_LABEL = "dhis2"

/** A clip entry that holds [text] as plain text. [label] is only used on Android. */
expect fun plainTextClipEntry(
    text: String,
    label: String = DEFAULT_CLIP_LABEL,
): ClipEntry

/**
 * Whether the platform itself confirms to the user that something was copied. Android 13 and
 * later show their own message, so the app should not show one too there.
 */
expect fun systemShowsCopyConfirmation(): Boolean

/** Copies [text] to the system clipboard as plain text. */
suspend fun Clipboard.copyText(
    text: String,
    label: String = DEFAULT_CLIP_LABEL,
) = setClipEntry(plainTextClipEntry(text, label))
