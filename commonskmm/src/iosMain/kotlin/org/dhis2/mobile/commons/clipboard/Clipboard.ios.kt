package org.dhis2.mobile.commons.clipboard

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry

@OptIn(ExperimentalComposeUiApi::class)
actual fun plainTextClipEntry(
    text: String,
    label: String,
): ClipEntry = ClipEntry.withPlainText(text)

// iOS only tells the user when an app reads the clipboard, not when one writes to it.
actual fun systemShowsCopyConfirmation(): Boolean = false
