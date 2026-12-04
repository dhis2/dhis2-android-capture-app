package org.dhis2.mobile.commons.files

import android.content.ContentResolver
import android.net.Uri
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SaveFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a file inside a root is accepted`() {
        val root = folder.newFolder("files")
        val file = File(root, "sdk_resources/image.png").apply { parentFile?.mkdirs() }

        assertTrue(file.isInside(listOf(root)))
    }

    @Test
    fun `a path that escapes the root with dot-dot is rejected`() {
        val root = folder.newFolder("files")
        folder.newFolder("other")
        val file = File(root, "../other/secret.db")

        assertFalse(file.isInside(listOf(root)))
    }

    @Test
    fun `a sibling folder that shares the root prefix is rejected`() {
        val root = folder.newFolder("files")
        val sibling = folder.newFolder("files_backup")

        assertFalse(File(sibling, "data.db").isInside(listOf(root)))
    }

    @Test
    fun `the root itself is rejected`() {
        val root = folder.newFolder("files")

        assertFalse(root.isInside(listOf(root)))
    }

    @Test
    fun `copies the file content to the destination`() {
        val content = "attachment".toByteArray()
        val source = folder.newFile("source.txt").apply { writeBytes(content) }
        val destination = mock<Uri>()
        val output = ByteArrayOutputStream()
        val contentResolver: ContentResolver = mock()
        whenever(contentResolver.openOutputStream(destination)) doReturn output

        var deleted = false

        copyFile(contentResolver, source, destination) { deleted = true }

        assertContentEquals(content, output.toByteArray())
        assertFalse(deleted)
    }

    @Test
    fun `fails without removing a destination that cannot be opened`() {
        val source = folder.newFile("source.txt")
        val destination = mock<Uri>()
        val contentResolver: ContentResolver = mock()
        whenever(contentResolver.openOutputStream(destination)) doReturn null
        var deleted = false

        assertFailsWith<IOException> { copyFile(contentResolver, source, destination) { deleted = true } }
        assertFalse(deleted)
    }

    @Test
    fun `fails and removes the partial destination when writing fails`() {
        val source = folder.newFile("source.txt").apply { writeBytes("attachment".toByteArray()) }
        val destination = mock<Uri>()
        val contentResolver: ContentResolver = mock()
        val failingOutput =
            object : OutputStream() {
                override fun write(b: Int): Unit = throw IOException("Disk full")
            }
        whenever(contentResolver.openOutputStream(destination)) doReturn failingOutput
        var deleted = false

        assertFailsWith<IOException> { copyFile(contentResolver, source, destination) { deleted = true } }
        assertTrue(deleted)
    }

    @Test
    fun `keeps the copy error when the destination cannot be removed`() {
        val source = folder.newFile("source.txt").apply { writeBytes("attachment".toByteArray()) }
        val destination = mock<Uri>()
        val contentResolver: ContentResolver = mock()
        val failingOutput =
            object : OutputStream() {
                override fun write(b: Int): Unit = throw IOException("Disk full")
            }
        whenever(contentResolver.openOutputStream(destination)) doReturn failingOutput

        val error =
            assertFailsWith<IOException> {
                copyFile(contentResolver, source, destination) { throw IllegalStateException("Not deletable") }
            }
        assertTrue(error.suppressed.single() is IllegalStateException)
    }
}
