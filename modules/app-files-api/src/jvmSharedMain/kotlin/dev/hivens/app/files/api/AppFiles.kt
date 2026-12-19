package dev.hivens.app.files.api

import java.nio.file.Path
import java.util.ServiceLoader

/**
 * Where this application keeps its files on the system it runs on.
 *
 * It answers the folder and nothing about what lies in it: whoever keeps something there names it itself.
 */
interface AppFiles {
    /**
     * The folder, which may not exist yet.
     *
     * Answered anew each time and not to be kept across [finishMove]: a move the person asked for is made as the
     * application starts, and the folder is another one after it.
     */
    val folder: Path

    /** Asks for everything to be moved to [target] at the next start, and answers whether that was written down. */
    fun moveTo(target: Path): Boolean

    /** Makes the move asked for, where one was. For the start, before anything opens a file in [folder]. */
    fun finishMove()

    companion object {
        /**
         * The provider's answer, found on the class path.
         *
         * It throws where there is none: every assembly that keeps files keeps them somewhere, and a made-up folder
         * would be a second place for a person's data that nothing looks in again.
         */
        val found: AppFiles by lazy {
            ServiceLoader.load(AppFiles::class.java, AppFiles::class.java.classLoader).firstOrNull()
                ?: error("Nothing answers ${AppFilesApi.ID} on the class path: the assembly brought nothing that knows where the files are")
        }
    }
}
