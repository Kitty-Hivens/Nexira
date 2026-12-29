package dev.hivens.nexira.host

import android.content.Context
import dev.hivens.app.files.api.AppFiles
import java.nio.file.Path

/**
 * The phone's answer to [AppFiles]: the folder the system gives the application.
 *
 * Only the application's context knows that folder, and a provider found on the class path is built with no
 * arguments, so [install] hands the folder over before anything asks.
 */
class PhoneFiles : AppFiles {

    override val folder: Path
        get() = installed ?: error("The phone's files were asked for before the application installed them")

    /** The system picks the folder, so there is nowhere else to move it. */
    override fun moveTo(target: Path): Boolean = false

    override fun finishMove() {}

    companion object {
        @Volatile
        private var installed: Path? = null

        /** Call in the application's start, before the graph or any store opens a file. */
        fun install(context: Context) {
            installed = context.applicationContext.filesDir.toPath()
        }
    }
}
