package dev.hivens.app.files

import dev.hivens.app.files.api.AppFiles
import dev.hivens.app.information.api.AppInformation
import dev.hivens.machine.Platform
import java.nio.file.Path

/**
 * The folder a desktop system has for an application's data, under the name of the application [name].
 *
 * The first of these that says something answers:
 * 1. `<NAME>_DATA_DIR` in the environment.
 * 2. The folder the person chose, kept by [FolderConf] outside of every folder it could name.
 * 3. The system's own place: `%LOCALAPPDATA%\\<Name>` on Windows, apart from where the application is installed,
 *    `~/Library/Application Support/<Name>` on macOS, and `$XDG_DATA_HOME/<name>` on Linux, `~/.local/share/<name>`
 *    where that is not set.
 *
 * Read before the log has a file, so nothing here makes a logger until it has something to say.
 */
class SystemAppFiles internal constructor(
    private val name: String,
    osName: String,
    private val home: Path,
    private val env: (String) -> String?,
) : AppFiles {

    /** For the contract, which makes it with nothing to hand it. */
    constructor() : this(
        name = AppInformation.found.name,
        osName = System.getProperty("os.name").orEmpty(),
        home = Path.of(System.getProperty("user.home") ?: "."),
        env = System::getenv,
    )

    private val system = Platform.classify(osName)
    private val word = name.lowercase()
    private val conf = FolderConf(home.resolve(".$word.conf"))
    private val move = FolderMove(conf)

    override val folder: Path
        get() = env("${name.uppercase()}_DATA_DIR")?.takeIf { it.isNotBlank() }?.let(Path::of)
            ?: conf.read()[FolderConf.FOLDER]?.let(Path::of)
            ?: ofTheSystem()

    override fun moveTo(target: Path): Boolean = move.schedule(folder, target)

    override fun finishMove() = move.applyPending()

    private fun ofTheSystem(): Path = when (system) {
        Platform.WINDOWS -> (env("LOCALAPPDATA")?.let(Path::of) ?: home.resolve("AppData").resolve("Local")).resolve(name)
        Platform.MACOS -> home.resolve("Library").resolve("Application Support").resolve(name)
        else -> (env("XDG_DATA_HOME")?.let(Path::of) ?: home.resolve(".local").resolve("share")).resolve(word)
    }
}
