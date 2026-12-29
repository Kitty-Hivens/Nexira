package dev.hivens.filedialog.api

import dev.hivens.platform.api.WindowHandle
import java.io.InputStream
import java.util.ServiceLoader

/**
 * The system dialogs to open files, pick a folder or choose where to save.
 *
 * Every call suspends until the user answers or dismisses the dialog. Cancelling the caller stops the wait but does not
 * close the dialog: no desktop can take a dialog back.
 */
interface FileDialogs {

    /** The picked files, empty on cancel. One file unless [FileDialog.multiple]. */
    suspend fun openFiles(dialog: FileDialog): List<Chosen>

    /** The picked folder, or null on cancel. */
    suspend fun openFolder(dialog: FileDialog): Chosen?

    /** The place to save to, which may not exist yet, or null on cancel. */
    suspend fun saveFile(dialog: FileDialog): Chosen?

    companion object {

        /** The provider on the class path, or null where the assembly brings none. Callers handle null. */
        val found: FileDialogs? by lazy {
            ServiceLoader.load(FileDialogs::class.java, FileDialogs::class.java.classLoader).firstOrNull()
        }
    }
}

/**
 * What a dialog is opened with. Every field is a request that some systems ignore, which is not a failure.
 *
 * - [window]: the parent window, so the dialog stays above it.
 * - [startIn]: the folder to open in.
 */
data class FileDialog(
    val window: WindowHandle? = null,
    val title: String? = null,
    val startIn: String? = null,
    val filters: List<FileFilter> = emptyList(),
    val multiple: Boolean = false,
)

/** One entry of the dialog's file type list: a [name] and [extensions] without the dot. */
data class FileFilter(val name: String, val extensions: List<String>)

/**
 * A picked file or folder. [address] is the system's name for it, not always a path: on Android and through a sandboxed
 * desktop portal it is a document address, and [path] is null. [open] reads the content in both cases.
 */
interface Chosen {
    val address: String

    /** The last part of the address. */
    val name: String

    /** The extension without the dot, lower case, or empty. */
    val extension: String

    /** The path on disk, or null where the system gives none. */
    val path: String?

    /** Opens the content. The caller closes the stream. Blocking: do not call it on the platform's thread. */
    fun open(): InputStream
}

/**
 * The dialog could not open: no desktop portal, no system chooser, or a refused window. Not a cancel, which returns an
 * empty answer. Show this one to the user.
 */
class FileDialogFailed(message: String) : RuntimeException(message.ifBlank { "the system drew no file dialog" })
