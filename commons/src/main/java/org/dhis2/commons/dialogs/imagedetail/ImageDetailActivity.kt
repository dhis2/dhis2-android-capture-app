package org.dhis2.commons.dialogs.imagedetail

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.dhis2.commons.R
import org.dhis2.mobile.commons.extensions.toImageBitmap
import org.dhis2.mobile.commons.files.FileShareSheet
import org.hisp.dhis.mobile.ui.designsystem.component.FullScreenImage
import java.io.File

class ImageDetailActivity : AppCompatActivity() {
    companion object {
        private const val ARG_IMAGE_TITLE = "arg_image_title"
        private const val ARG_IMAGE_PATH = "arg_image_path"

        fun intent(
            context: Context,
            title: String?,
            imagePath: String,
        ): Intent =
            Intent(context, ImageDetailActivity::class.java).apply {
                putExtra(ARG_IMAGE_TITLE, title)
                putExtra(ARG_IMAGE_PATH, imagePath)
            }
    }

    private val fileShareSheet by lazy { FileShareSheet(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra(ARG_IMAGE_TITLE)
        val imagePath = intent.getStringExtra(ARG_IMAGE_PATH)!!

        setContent {
            val painter =
                remember(imagePath) {
                    imagePath.toImageBitmap()?.let { BitmapPainter(it) }
                }

            // FullScreenImage always shows both buttons: both open the same share sheet, which
            // also offers saving a copy on the device.
            FullScreenImage(
                painter = painter!!,
                title = title.orEmpty(),
                onDismiss = { finish() },
                onDownloadButtonClick = { shareImage(imagePath) },
                onShareButtonClick = { shareImage(imagePath) },
            )
        }
    }

    private fun shareImage(imagePath: String) {
        lifecycleScope.launch {
            val opened =
                try {
                    fileShareSheet.open(File(imagePath))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
            if (!opened) {
                Toast
                    .makeText(
                        this@ImageDetailActivity,
                        getString(R.string.file_download_error),
                        Toast.LENGTH_SHORT,
                    ).show()
            }
        }
    }
}
