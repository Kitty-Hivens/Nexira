package dev.hivens.filepicker

import dev.hivens.filedialog.api.Chosen
import dev.hivens.filedialog.api.FileDialog
import dev.hivens.filedialog.api.FileDialogFailed
import dev.hivens.filedialog.api.FileDialogs
import dev.hivens.filedialog.api.FileFilter
import dev.hivens.filepicker.api.FileRequest
import dev.hivens.filepicker.api.PickedFile
import dev.hivens.platform.api.WindowHandle
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory
import java.io.InputStream

private val log = LoggerFactory.getLogger("FilePicker")

/**
 * Opens [dialogs] over the window [window] answers. A dialog that could not be opened is a failure and a dismissed one an
 * empty answer: the first is a desktop that draws no chooser, which the person is told.
 */
internal class SystemPicker(private val dialogs: FileDialogs?, private val window: () -> Long?) {

    suspend fun pick(request: FileRequest): Result<List<PickedFile>> {
        if (dialogs == null) {
            log.warn("Nothing in this build draws file dialogs, so there is none to open")
            return Result.failure(FileDialogFailed("no file dialogs in this build"))
        }
        val dialog = FileDialog(
            window = window()?.let(::WindowHandle),
            title = request.title,
            startIn = request.startIn,
            filters = request.filters(),
            multiple = request.multiple,
        )
        return try {
            val picked = if (request.directory) listOfNotNull(dialogs.openFolder(dialog)) else dialogs.openFiles(dialog)
            log.info("File picker closed: {}", if (picked.isEmpty()) "cancelled" else "selected")
            Result.success(picked.map(::Picked))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error("File picker failed to open", e)
            Result.failure(e)
        } catch (e: LinkageError) {
            // A runtime image built without the module the backend loads.
            log.error("File picker failed to open", e)
            Result.failure(e)
        }
    }
}

// Named by the extensions themselves: words for the type line would be this module's in another module's dialog.
private fun FileRequest.filters(): List<FileFilter> {
    val shown = extensions ?: MEDIA.takeIf { media } ?: return emptyList()
    return listOf(FileFilter(shown.joinToString(", "), shown))
}

private val MEDIA = listOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "mp4", "webm", "mkv", "mov", "avi")

private class Picked(private val chosen: Chosen) : PickedFile {
    override val name: String get() = chosen.name
    override val extension: String get() = chosen.extension
    override val path: String? get() = chosen.path

    override fun openStream(): InputStream = chosen.open()
}
