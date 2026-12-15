package org.dhis2.mobile.about.ui.screen

import kotlin.test.Test
import kotlin.test.assertEquals

class InstallDetailsTextTest {
    @Test
    fun writesOneLabelAndValueLinePerRowInOrder() {
        val rows =
            listOf(
                "Version" to "3.6.0 (abc1234)",
                "SDK" to "1.16.0",
                "Server" to "https://play.dhis2.org/dev",
            )

        val text = installDetailsText(rows)

        assertEquals(
            "Version: 3.6.0 (abc1234)\nSDK: 1.16.0\nServer: https://play.dhis2.org/dev",
            text,
        )
    }

    @Test
    fun returnsAnEmptyTextWhenThereAreNoRows() {
        assertEquals("", installDetailsText(emptyList()))
    }
}
