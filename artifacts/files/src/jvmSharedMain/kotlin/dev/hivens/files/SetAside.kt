package dev.hivens.files

import java.nio.file.Files
import java.nio.file.Path

/**
 * Moves [file], which could not be read, to a name of its own beside it, and answers that name. For a file whose owner goes
 * on without it: the next save writes over it, and one comma too many in an edit by hand costs everything it held.
 */
fun setAside(file: Path): Result<Path> = runCatching {
    Files.move(file, file.resolveSibling("${file.fileName}.unreadable-${System.currentTimeMillis()}"))
}
