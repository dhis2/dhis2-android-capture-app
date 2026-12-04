package org.dhis2.mobile.commons.clipboard

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import java.awt.datatransfer.StringSelection

@OptIn(ExperimentalComposeUiApi::class)
actual fun plainTextClipEntry(
    text: String,
    label: String,
): ClipEntry = ClipEntry(StringSelection(text))

actual fun systemShowsCopyConfirmation(): Boolean = false
