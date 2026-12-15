package org.dhis2.mobile.commons.files

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.kotlin.mock
import org.mockito.kotlin.verifyNoInteractions
import java.io.File
import kotlin.test.assertFalse

class FileShareSheetTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a file that does not exist is not shared`() =
        runBlocking {
            val context: Context = mock()

            val opened = FileShareSheet(context).open(File(folder.root, "deleted.png"))

            assertFalse(opened)
            verifyNoInteractions(context)
        }

    @Test
    fun `a folder is not shared`() =
        runBlocking {
            val context: Context = mock()

            val opened = FileShareSheet(context).open(folder.newFolder("images"))

            assertFalse(opened)
            verifyNoInteractions(context)
        }
}
