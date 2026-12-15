package org.dhis2.mobile.commons.files

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.dhis2.mobile.commons.resources.Res
import org.dhis2.mobile.commons.resources.file_save_error
import org.dhis2.mobile.commons.resources.file_saved
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber
import java.io.File
import java.io.IOException

/**
 * The "Save to device" entry of [FileShareSheet]: asks the user where to store a copy of a private
 * file (Storage Access Framework, no storage permission needed), writes it there and closes.
 * It has no UI of its own.
 */
class SaveFileActivity :
    ComponentActivity(),
    KoinComponent {
    private val dispatcher: Dispatcher by inject()
    private var saving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Recreated while copying (a configuration change the manifest does not handle): the copy
        // belonged to the destroyed instance, so there is nothing left to wait for.
        if (savedInstanceState?.getBoolean(KEY_SAVING) == true) {
            finish()
            return
        }
        val source =
            intent
                .getStringExtra(EXTRA_PATH)
                ?.let(::File)
                ?.takeIf { it.isFile && it.isInside(listOf(filesDir, cacheDir)) }
        if (source == null) {
            Timber.w("Nothing to save: the file is missing or outside the app storage")
            finishWith(Res.string.file_save_error)
            return
        }
        val mimeType = intent.getStringExtra(EXTRA_MIME_TYPE) ?: source.mimeType()
        val name = intent.getStringExtra(EXTRA_NAME) ?: source.name

        val createDocument =
            registerForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { destination ->
                if (destination == null) finish() else save(source, destination)
            }
        // After the activity is recreated the picker is already open: wait for its result.
        if (savedInstanceState == null) {
            try {
                createDocument.launch(name)
            } catch (e: ActivityNotFoundException) {
                Timber.w(e, "No app can create a document")
                finishWith(Res.string.file_save_error)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_SAVING, saving)
    }

    private fun save(
        source: File,
        destination: Uri,
    ) {
        saving = true
        lifecycleScope.launch {
            val saved =
                try {
                    withContext(dispatcher.io) { copyFile(contentResolver, source, destination) }
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.e(e, "Could not save the file")
                    false
                }
            finishWith(if (saved) Res.string.file_saved else Res.string.file_save_error)
        }
    }

    private fun finishWith(message: StringResource) {
        lifecycleScope.launch {
            Toast.makeText(applicationContext, getString(message), Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    companion object {
        private const val EXTRA_PATH = "org.dhis2.mobile.commons.files.PATH"
        private const val EXTRA_NAME = "org.dhis2.mobile.commons.files.NAME"
        private const val EXTRA_MIME_TYPE = "org.dhis2.mobile.commons.files.MIME_TYPE"
        private const val KEY_SAVING = "saving"

        fun intent(
            context: Context,
            file: File,
            suggestedName: String,
            mimeType: String,
        ): Intent =
            Intent(context, SaveFileActivity::class.java)
                .putExtra(EXTRA_PATH, file.absolutePath)
                .putExtra(EXTRA_NAME, suggestedName)
                .putExtra(EXTRA_MIME_TYPE, mimeType)
    }
}

/**
 * Copies [source] into the document at [destination] and throws if it cannot be written. When
 * writing fails, the partial document is removed with [deleteDestination]. When the destination
 * cannot even be opened it is left alone: it may be an existing file the user chose to overwrite,
 * which has not been touched.
 */
internal fun copyFile(
    contentResolver: ContentResolver,
    source: File,
    destination: Uri,
    deleteDestination: () -> Unit = { DocumentsContract.deleteDocument(contentResolver, destination) },
) {
    val output =
        contentResolver.openOutputStream(destination)
            ?: throw IOException("Could not open the destination document")
    try {
        output.use { out -> source.inputStream().use { it.copyTo(out) } }
    } catch (e: Exception) {
        try {
            deleteDestination()
        } catch (deleteError: Exception) {
            e.addSuppressed(deleteError)
        }
        throw e
    }
}
