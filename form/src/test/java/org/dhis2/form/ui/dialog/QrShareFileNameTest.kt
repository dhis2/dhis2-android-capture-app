package org.dhis2.form.ui.dialog

import org.dhis2.form.model.UiRenderType
import org.junit.Assert.assertEquals
import org.junit.Test

class QrShareFileNameTest {
    @Test
    fun `a barcode is offered with a generic barcode name`() {
        assertEquals("barcode.png", qrShareFileName(UiRenderType.BAR_CODE))
    }

    @Test
    fun `other codes are offered with a generic QR code name`() {
        listOf(UiRenderType.QR_CODE, UiRenderType.GS1_DATAMATRIX, null).forEach { renderingType ->
            assertEquals("qr_code.png", qrShareFileName(renderingType))
        }
    }
}
