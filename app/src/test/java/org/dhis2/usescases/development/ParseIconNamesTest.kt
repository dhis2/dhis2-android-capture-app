package org.dhis2.usescases.development

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ParseIconNamesTest {
    @Test
    fun `reads a JSON list of icon names`() {
        assertEquals(listOf("ic_man", "ic_woman"), parseIconNames("""["ic_man","ic_woman"]"""))
    }

    @Test
    fun `reads the icon names shipped with the app`() {
        val iconNames = parseIconNames(File("src/main/res/raw/icon_names.json").readText())

        assertEquals(313, iconNames.size)
        assertEquals("ic_male_and_female", iconNames.first())
        assertEquals("ic_doctor_male", iconNames.last())
    }
}
