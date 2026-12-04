package org.dhis2.mobile.commons.files

import android.content.Context
import androidx.core.content.FileProvider
import org.dhis2.mobile.commons.R

/** Gives other apps temporary read access to files in the app's internal files and cache. */
class ShareFileProvider : FileProvider(R.xml.share_file_paths) {
    companion object {
        fun authority(context: Context) = "${context.packageName}.commons.files.ShareFileProvider"
    }
}
