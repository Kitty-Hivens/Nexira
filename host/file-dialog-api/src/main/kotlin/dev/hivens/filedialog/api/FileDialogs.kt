package dev.hivens.filedialog.api

import dev.hivens.platform.api.WindowHandle
import java.io.InputStream
import java.util.ServiceLoader

/**
 * Asking the person for a file, a folder or somewhere to save, through whatever dialog their system draws.
 *
 * Every call suspends until the person answers or dismisses the dialog, and cancelling the caller gives up WAITING
 * for the answer. It does not close the dialog, because no desktop offers a way to take a dialog back once its
 * system has it. Said here rather than discovered: the launcher already carried a wrapper whose own notes listed that
 * as an unknown.
 *
 * The dialog belongs to the windowing system, so a provider of this is the same kind of thing as a window provider,
 * and an assembly that draws nothing at all can leave it out.
 */
interface FileDialogs {

    /** Files the person picks, empty where they cancelled. One file unless [FileDialog.multiple] says otherwise. */
    suspend fun openFiles(dialog: FileDialog): List<Chosen>

    /** A folder the person picks, or null where they cancelled. */
    suspend fun openFolder(dialog: FileDialog): Chosen?

    /** Somewhere to save, which may not exist yet, or null where the person cancelled. */
    suspend fun saveFile(dialog: FileDialog): Chosen?

    companion object {

        /**
         * What asks the person for a file in this build, found on the class path, or null where the assembly brought nothing that does.
         *
         * The contract finds its own provider, the way the platform's and the window's do, so an application names
         * this contract and no provider of it. Null rather than a throw, because this is not something an
         * application cannot run without: an assembly that leaves it out simply does without, which is what every
         * caller of this already has to handle.
         */
        val found: FileDialogs? by lazy {
            ServiceLoader.load(FileDialogs::class.java, FileDialogs::class.java.classLoader).firstOrNull()
        }
    }
}

/**
 * What a dialog is opened with.
 *
 * [window] is the window it belongs to, so a system that can keep a dialog over its own window does. Several systems
 * ignore it, as several ignore [filters], [startIn] and [multiple]: each is a request, and a dialog that ignored one
 * is not a failure.
 */
data class FileDialog(
    val window: WindowHandle? = null,
    val title: String? = null,
    /** A folder to open in, where the system honours one. */
    val startIn: String? = null,
    val filters: List<FileFilter> = emptyList(),
    val multiple: Boolean = false,
)

/**
 * One line of a dialog's "files of type" list: what to call it, and the extensions it covers, without a dot.
 *
 * Extensions rather than a pattern of some system's own, because every system spells a pattern differently and the
 * launcher only ever wants "these kinds of file".
 */
data class FileFilter(val name: String, val extensions: List<String>)

/**
 * Something the person chose.
 *
 * [address] is how the system named it, which is NOT always a path: a phone hands over a document address instead,
 * and so does a desktop portal sandboxed from the file. So [path] is null there, and [open] is the way to read it
 * that works either way. A caller that insists on a path is a caller that breaks on a phone.
 */
interface Chosen {
    val address: String

    /** What a person calls it: the last part of the address, with no folder in front. */
    val name: String

    /** The extension with no dot, lower case, or empty where it has none. */
    val extension: String

    /** Where it is on disk, or null where the system handed over no path. */
    val path: String?

    /** Its bytes, as a stream the caller closes. Blocking, so off the platform's thread. */
    fun open(): InputStream
}

/**
 * The dialog could not be opened at all: no desktop portal, no system chooser, a window the system refused.
 *
 * A separate thing from a cancel, and the contract insists on the difference. A person who changed their mind leaves
 * an empty answer and nothing to report; a desktop that cannot draw a chooser is something the person has to be told
 * about, and a caller that treats the two alike will quietly do nothing on a machine where this never works.
 */
class FileDialogFailed(message: String) : RuntimeException(message.ifBlank { "the system drew no file dialog" })
