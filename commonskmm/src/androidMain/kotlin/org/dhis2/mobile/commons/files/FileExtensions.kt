package org.dhis2.mobile.commons.files

import android.webkit.MimeTypeMap
import java.io.File

internal fun File.mimeType(): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase())
        ?: "application/octet-stream"

/** True when this file is inside one of [roots], after resolving `..` and links. */
internal fun File.isInside(roots: List<File>): Boolean {
    val path = canonicalFile.path
    return roots.any { root ->
        val rootPath = root.canonicalFile.path
        path.startsWith(rootPath + File.separator)
    }
}
