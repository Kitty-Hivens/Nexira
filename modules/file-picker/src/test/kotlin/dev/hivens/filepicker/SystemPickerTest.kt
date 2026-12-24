package dev.hivens.filepicker

import dev.hivens.filedialog.api.Chosen
import dev.hivens.filedialog.api.FileDialog
import dev.hivens.filedialog.api.FileDialogFailed
import dev.hivens.filedialog.api.FileDialogs
import dev.hivens.filepicker.api.FileRequest
import dev.hivens.platform.api.WindowHandle
import kotlinx.coroutines.test.runTest
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class SystemPickerTest {

    private class File(override val name: String) : Chosen {
        override val address: String get() = "/home/a/$name"
        override val extension: String get() = name.substringAfterLast('.', "")
        override val path: String? get() = address
        override fun open(): InputStream = InputStream.nullInputStream()
    }

    private class Dialogs(private val answer: () -> List<Chosen>) : FileDialogs {
        val files = ArrayList<FileDialog>()
        val folders = ArrayList<FileDialog>()

        override suspend fun openFiles(dialog: FileDialog): List<Chosen> = answer().also { files += dialog }

        override suspend fun openFolder(dialog: FileDialog): Chosen? = answer().firstOrNull().also { folders += dialog }

        override suspend fun saveFile(dialog: FileDialog): Chosen? = null
    }

    @Test
    fun `a dialog stands over the window that asked, as it is when it asks`() = runTest {
        val dialogs = Dialogs { listOf(File("a.png")) }
        var window: Long? = null
        val picker = SystemPicker(dialogs) { window }
        picker.pick(FileRequest())
        window = 7
        picker.pick(FileRequest())
        assertEquals(listOf(null, WindowHandle(7)), dialogs.files.map { it.window })
    }

    @Test
    fun `what is asked for reaches the dialog, and what is picked comes back`() = runTest {
        val dialogs = Dialogs { listOf(File("a.mrpack"), File("b.zip")) }
        val request = FileRequest(title = "Import", extensions = listOf("mrpack", "zip"), multiple = true, startIn = "/home/a")
        val picked = SystemPicker(dialogs) { null }.pick(request).getOrThrow()

        assertEquals(listOf("/home/a/a.mrpack", "/home/a/b.zip"), picked.map { it.path })
        val dialog = dialogs.files.single()
        assertEquals("Import", dialog.title)
        assertEquals("/home/a", dialog.startIn)
        assertEquals(true, dialog.multiple)
        assertEquals(listOf("mrpack", "zip"), dialog.filters.single().extensions)
    }

    @Test
    fun `a folder is asked for as a folder, and with no type any file is shown`() = runTest {
        val dialogs = Dialogs { listOf(File("packs")) }
        SystemPicker(dialogs) { null }.pick(FileRequest(directory = true))
        assertEquals(1, dialogs.folders.size)
        assertEquals(emptyList(), dialogs.folders.single().filters)
        assertEquals(emptyList(), dialogs.files)
    }

    @Test
    fun `a dismissed dialog is an empty answer and one that did not open is a failure`() = runTest {
        assertEquals(emptyList(), SystemPicker(Dialogs { emptyList() }) { null }.pick(FileRequest()).getOrThrow())
        val refused = SystemPicker(Dialogs { throw FileDialogFailed("no portal") }) { null }.pick(FileRequest())
        assertEquals("no portal", refused.exceptionOrNull()?.message)
        assertNull(refused.getOrNull())
        assertIs<FileDialogFailed>(SystemPicker(null) { null }.pick(FileRequest()).exceptionOrNull())
    }
}
