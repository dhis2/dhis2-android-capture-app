package org.dhis2.mobile.commons.files

import android.app.Activity
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.LabeledIntent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.chooser.ChooserAction
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import org.dhis2.mobile.commons.resources.Res
import org.dhis2.mobile.commons.resources.save_to_device
import org.jetbrains.compose.resources.getString
import timber.log.Timber
import java.io.File

/**
 * Lets the user decide what to do with a file the app keeps in its private storage: share it
 * (email, messaging, Drive…) through the system share sheet, or save a copy on the device with an
 * extra "Save to device" entry that asks for the destination (Storage Access Framework).
 *
 * Nothing is written to shared storage unless the user picks that entry and a destination.
 */
class FileShareSheet(
    private val context: Context,
) {
    /**
     * Opens the share sheet for [file], which must be in the app's internal files or cache
     * directory. [suggestedName] is the name offered when saving a copy. Returns false, and logs
     * why, when the file does not exist, is outside those directories, or no app can handle it.
     */
    suspend fun open(
        file: File,
        suggestedName: String = file.name,
    ): Boolean {
        if (!file.isFile) {
            Timber.w("Cannot share %s: the file does not exist", file.name)
            return false
        }
        val mimeType = file.mimeType()
        val uri =
            try {
                FileProvider.getUriForFile(context, ShareFileProvider.authority(context), file)
            } catch (e: IllegalArgumentException) {
                Timber.w(e, "Cannot share %s: it is outside the shareable directories", file.name)
                return false
            }
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        val saveLabel = getString(Res.string.save_to_device)
        val save = SaveFileActivity.intent(context, file, suggestedName, mimeType)
        val chooser =
            Intent.createChooser(send, null).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    putExtra(Intent.EXTRA_CHOOSER_CUSTOM_ACTIONS, arrayOf(saveAction(save, saveLabel, file)))
                } else {
                    putExtra(
                        Intent.EXTRA_INITIAL_INTENTS,
                        arrayOf(LabeledIntent(save, context.packageName, saveLabel, android.R.drawable.ic_menu_save)),
                    )
                }
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        return try {
            context.startActivity(chooser)
            true
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "No activity can share %s", mimeType)
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun saveAction(
        save: Intent,
        label: String,
        file: File,
    ): ChooserAction {
        val pendingIntent =
            PendingIntent.getActivity(
                context,
                file.absolutePath.hashCode(),
                save,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        return ChooserAction
            .Builder(Icon.createWithResource("android", android.R.drawable.ic_menu_save), label, pendingIntent)
            .build()
    }
}
