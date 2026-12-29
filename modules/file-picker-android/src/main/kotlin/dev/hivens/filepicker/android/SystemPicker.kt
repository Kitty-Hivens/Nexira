package dev.hivens.filepicker.android

import dev.hivens.filepicker.api.FileRequest
import dev.hivens.filepicker.api.PickedFile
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.asInputStream
import kotlinx.io.buffered
import org.slf4j.LoggerFactory
import java.io.File
import java.io.InputStream

private val log = LoggerFactory.getLogger("FilePicker")

/** Opens the picker [request] asks for, on the thread the system takes it from. */
internal suspend fun pickWithSystem(request: FileRequest): Result<List<PickedFile>> = withContext(Dispatchers.Main) {
    val startIn = request.startIn?.let { PlatformFile(File(it)) }
    try {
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
