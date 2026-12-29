package dev.hivens.app.files.api

import java.nio.file.Path
import java.util.ServiceLoader

/** The application's data folder. What goes inside belongs to each module. */
interface AppFiles {
    /** The folder, which may not exist yet. Do not keep it across [finishMove], which may change it. */
    val folder: Path

    /** Schedules a move of everything to [target] at the next start. False when the request could not be saved. */
    fun moveTo(target: Path): Boolean

    /** Performs a scheduled move. Call it at start, before anything opens a file in [folder]. */
    fun finishMove()

    companion object {
        /** The provider on the class path. Throws where the assembly brings none. */
        val found: AppFiles by lazy {
            ServiceLoader.load(AppFiles::class.java, AppFiles::class.java.classLoader).firstOrNull()
                ?: error("Nothing answers ${AppFilesApi.ID} on the class path: the assembly brought nothing that knows where the files are")
        }
    }
}
