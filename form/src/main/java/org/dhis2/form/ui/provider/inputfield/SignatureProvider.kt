package org.dhis2.form.ui.provider.inputfield

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.dhis2.form.extensions.inputState
import org.dhis2.form.extensions.legend
import org.dhis2.form.extensions.supportingText
import org.dhis2.form.model.FieldUiModel
import org.dhis2.form.model.UiEventType
import org.dhis2.form.ui.intent.FormIntent
import org.dhis2.mobile.commons.extensions.fileResourcePath
import org.dhis2.mobile.commons.files.createSignatureFile
import org.hisp.dhis.android.core.common.ValueType
import org.hisp.dhis.mobile.ui.designsystem.component.InputSignature
import java.io.File

@Composable
fun ProvideInputSignature(
    modifier: Modifier,
    fieldUiModel: FieldUiModel,
) {
    val context = LocalContext.current

    val imageBitmap: ImageBitmap? by produceState(null, fieldUiModel.value) {
        value =
            withContext(Dispatchers.IO) {
                fieldUiModel.value?.fileResourcePath()?.let { path ->
                    File(path)
                        .takeIf { it.exists() }
                        ?.let { BitmapFactory.decodeFile(it.absolutePath) }
                        ?.asImageBitmap()
                }
            }
    }

    key(imageBitmap) {
        InputSignature(
            modifier = modifier,
            title = fieldUiModel.label,
            state = fieldUiModel.inputState(),
            supportingText = fieldUiModel.supportingText(),
            legendData = fieldUiModel.legend(),
            isRequired = fieldUiModel.mandatory,
            load = { imageBitmap },
            painterFor =
                imageBitmap?.let {
                    { image ->
                        BitmapPainter(image!!)
                    }
                },
            // The thumbnail button and both full-screen buttons open the same share sheet, which
            // also offers saving a copy: nothing is downloaded silently.
            onDownloadButtonClick = {
                fieldUiModel.invokeUiEvent(UiEventType.OPEN_FILE)
            },
            onResetButtonClicked = {
                fieldUiModel.onClear()
            },
            onShareButtonClick = {
                fieldUiModel.invokeUiEvent(UiEventType.OPEN_FILE)
            },
            onSaveSignature = {
                it.asAndroidBitmap().let {
                    val file = createSignatureFile(context)
                    file.outputStream().use { out ->
                        it.compress(Bitmap.CompressFormat.PNG, 85, out)
                        out.flush()
                    }
                    fieldUiModel.invokeIntent(
                        FormIntent.OnStoreFile(
                            fieldUiModel.uid,
                            file.path,
                            ValueType.IMAGE,
                        ),
                    )
                }
            },
        )
    }
}
