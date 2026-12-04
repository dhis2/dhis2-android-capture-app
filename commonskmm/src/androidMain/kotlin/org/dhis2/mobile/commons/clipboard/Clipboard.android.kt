package org.dhis2.mobile.commons.clipboard

import android.content.ClipData
import android.os.Build
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.toClipEntry

actual fun plainTextClipEntry(
    text: String,
    label: String,
): ClipEntry = ClipData.newPlainText(label, text).toClipEntry()

actual fun systemShowsCopyConfirmation(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
