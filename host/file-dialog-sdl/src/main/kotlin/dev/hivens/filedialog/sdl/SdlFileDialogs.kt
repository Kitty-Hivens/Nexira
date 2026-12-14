package dev.hivens.filedialog.sdl

import dev.hivens.filedialog.api.Chosen
import dev.hivens.filedialog.api.FileDialog
import dev.hivens.filedialog.api.FileDialogFailed
import dev.hivens.filedialog.api.FileDialogs
import dev.hivens.platform.api.Platform
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withContext
import org.lwjgl.sdl.SDLDialog.SDL_ShowOpenFileDialog
import org.lwjgl.sdl.SDLDialog.SDL_ShowOpenFolderDialog
import org.lwjgl.sdl.SDLDialog.SDL_ShowSaveFileDialog
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDL_DialogFileCallback
import org.lwjgl.sdl.SDL_DialogFileFilter
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowFromID
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.memGetAddress
import org.lwjgl.system.MemoryUtil.memUTF8
import org.slf4j.LoggerFactory
import java.io.File
import java.io.InputStream

/**
 * SDL3 answering the file dialog contract: the desktop's own chooser, through the XDG portal on Linux and the
 * system's native dialog elsewhere.
 *
 * SDL hands the answer back through a callback rather than by returning, so each call here waits on a deferred the
 * callback completes. The call that opens the dialog goes on the platform's thread, because that is where the
 * windowing system allows it.
 *
 * **The answer arrives through the platform's PUMP, so one has to be running or the dialog never answers.** Measured
 * against a real portal, with the dialog closed from outside at the same moment in both runs: pumping, the answer
 * landed at 20386ms, exactly when the dialog was closed; with the pump stopped at 2009ms, the dialog opened, was
 * closed the same way, and nothing ever came back. The dialog itself still appears either way, which is what makes
 * this worth writing down: the failure is a wait that never ends, not an error.
 *
 * So this cannot serve an application that has no SDL loop. The old launcher draws on AWT and has none, so it keeps
 * its own file dialog library until it moves onto this host, and that is a sequencing fact rather than a preference.
 *
 * It takes the platform's CONTRACT rather than SDL's pump, so it would work against any other pump answering the same
 * contract. The root build fails if this module ever names another provider.
 */
class SdlFileDialogs @JvmOverloads constructor(
    /**
     * The pump this stands on. Taken from the platform's own contract where the caller names none, which is what
     * the service lookup does: there is one pump in a process, so there is nothing to choose and nothing for an
     * application to hand over. A test that runs its own pump passes it.
     */
    private val platform: Platform = Platform.found,
) : FileDialogs {

    private val log = LoggerFactory.getLogger(SdlFileDialogs::class.java)

    override suspend fun openFiles(dialog: FileDialog): List<Chosen> =
        ask(dialog) { callback, window, filters, startIn ->
            SDL_ShowOpenFileDialog(callback, 0L, window, filters, startIn, dialog.multiple)
        }

    override suspend fun openFolder(dialog: FileDialog): Chosen? =
        ask(dialog) { callback, window, _, startIn ->
            SDL_ShowOpenFolderDialog(callback, 0L, window, startIn, false)
        }.firstOrNull()

    override suspend fun saveFile(dialog: FileDialog): Chosen? =
        ask(dialog) { callback, window, filters, startIn ->
            SDL_ShowSaveFileDialog(callback, 0L, window, filters, startIn)
        }.firstOrNull()

    /**
     * Opens a dialog with [show] and waits for what the person did.
     *
     * The callback and the filters are held until the answer arrives: SDL reads both from native code after this
     * function has returned, and a callback freed while SDL still holds it is a crash inside the dialog rather than
     * an exception here. The filters are allocated off the stack for the same reason, since a stack frame is gone the
     * moment the call returns.
     */
    private suspend fun ask(
        dialog: FileDialog,
        show: (SDL_DialogFileCallback, Long, SDL_DialogFileFilter.Buffer?, CharSequence?) -> Unit,
    ): List<Chosen> {
        val answer = CompletableDeferred<List<Chosen>>()
        val callback = SDL_DialogFileCallback.create { _, filelist, _ ->
            // A dialog that could not open is NOT a cancel, and the two arriving as one empty list is how a desktop
            // with no portal at all looks exactly like a person who changed their mind. Measured: with the session
            // bus out of reach the dialog never appeared and this reported a cancel.
            if (filelist == 0L) answer.completeExceptionally(FileDialogFailed(SDL_GetError().orEmpty()))
            else answer.complete(read(filelist))
        }
        val filters = filters(dialog)
        try {
            withContext(platform.main) {
                val window = dialog.window?.let { SDL_GetWindowFromID(it.id.toInt()) } ?: 0L
                show(callback, window, filters, dialog.startIn)
            }
            return answer.await()
        } finally {
            // Only once the answer is in, or the wait was given up on, and in that second case SDL may still call
            // into a callback that is gone. Freeing it is still right: holding every callback of every dialog a
            // person ever cancelled is a leak with no end, and the alternative is a crash that only happens after a
            // cancel. Recorded rather than silently chosen.
            callback.free()
            filters?.free()
        }
    }

    /**
     * What SDL handed back, once it is known not to be a failure: a list whose first entry is null is a cancel, and
     * anything else is what the person chose.
     */
    private fun read(filelist: Long): List<Chosen> {
        val chosen = ArrayList<Chosen>()
        var at = filelist
        while (true) {
            val entry = memGetAddress(at)
            if (entry == 0L) break
            chosen += SdlChosen(memUTF8(entry))
            at += Long.SIZE_BYTES
        }
        log.info("file dialog closed: {}", if (chosen.isEmpty()) "cancelled" else "${chosen.size} chosen")
        return chosen
    }

    /** The "files of type" list, or null where nothing was asked for, which SDL reads as every file. */
    private fun filters(dialog: FileDialog): SDL_DialogFileFilter.Buffer? {
        if (dialog.filters.isEmpty()) return null
        val buffer = SDL_DialogFileFilter.calloc(dialog.filters.size)
        dialog.filters.forEachIndexed { at, filter ->
            // SDL spells a filter's extensions as one string joined by semicolons, and wants them without a dot.
            buffer[at].set(
                MemoryStack.stackGet().UTF8(filter.name),
                MemoryStack.stackGet().UTF8(filter.extensions.joinToString(";") { it.removePrefix(".") }),
            )
        }
        return buffer
    }
}

/**
 * One address SDL handed back.
 *
 * On a desktop it is a path. On a phone it is a document address, and on a desktop behind a sandboxed portal it can be
 * one too, so [path] answers only where there really is a file to point at.
 */
private class SdlChosen(override val address: String) : Chosen {

    override val name: String get() = address.substringAfterLast('/').substringAfterLast('\\')

    override val extension: String get() = name.substringAfterLast('.', "").lowercase()

    override val path: String? get() = File(address).takeIf { it.isAbsolute && it.exists() }?.path

    override fun open(): InputStream = File(address).inputStream()
}
