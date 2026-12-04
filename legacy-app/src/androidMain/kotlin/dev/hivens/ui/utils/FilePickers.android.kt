package dev.hivens.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hivens.ui.host.HostWindow
import dev.hivens.widget.api.FileRequest
import dev.hivens.widget.api.PickedFile
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openDirectoryPicker
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.extension
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.path
import io.github.vinceglb.filekit.source
import kotlinx.coroutines.CancellationException
import kotlinx.io.asInputStream
import kotlinx.io.buffered
import org.slf4j.LoggerFactory
import java.io.File
import java.io.InputStream

private val log = LoggerFactory.getLogger("FilePicker")

// The system picker draws its own title and has no owner window to name.
@Composable
internal actual fun rememberFileDialogOwner(host: HostWindow?): FileDialogOwner = remember(host) {
    FileDialogOwner { request -> pickWithFileKit(request) }
}

private suspend fun pickWithFileKit(request: FileRequest): Result<List<PickedFile>> {
    val startIn = request.startIn?.let { PlatformFile(File(it)) }
    return try {
        val picked = when {
            request.directory -> listOfNotNull(FileKit.openDirectoryPicker(directory = startIn))
            request.multiple -> FileKit.openFilePicker(type = request.type(), mode = FileKitMode.Multiple(), directory = startIn).orEmpty()
            else -> listOfNotNull(FileKit.openFilePicker(type = request.type(), directory = startIn))
        }
        log.info("File picker closed: {}", if (picked.isEmpty()) "cancelled" else "selected")
        Result.success(picked.map(::Picked))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.error("File picker failed to open", e)
        Result.failure(e)
    }
}

private fun FileRequest.type(): FileKitType =
    extensions?.let { FileKitType.File(extensions = it) } ?: if (media) FileKitType.ImageAndVideo else FileKitType.File()

/** A picked [file] as widgets get it. A phone's document provider hands over a content address, which is no path. */
private class Picked(private val file: PlatformFile) : PickedFile {
    override val name: String get() = file.name
    override val extension: String get() = file.extension
    override val path: String? get() = file.path.takeIf { File(it).isAbsolute && File(it).exists() }

    override fun openStream(): InputStream = file.source().buffered().asInputStream()
}
