package dev.hivens.launch

import dev.hivens.files.AtomicFiles
import dev.hivens.files.readUtf8
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

/** What tells a game's process from any other: its id, which a system gives out again, and when it started. */
@Serializable
data class GameProcess(val pid: Long, val startedAtMillis: Long)

/** The game that is up and the pack it is of. */
@Serializable
internal data class RunningGame(val packId: String, val process: GameProcess)

/**
 * [RunningGame] on disk for as long as the game runs, so a launcher that quit and left it running, or was killed, is
 * followed by one that finds it. A file that cannot be written or read costs the hours of that game and nothing else.
 */
internal class RunningGameFile(dataDir: Path) {
    private val file = dataDir.resolve("running-game.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val log = LoggerFactory.getLogger(RunningGameFile::class.java)

    fun write(game: RunningGame) {
        runCatching { AtomicFiles.writeString(file, json.encodeToString(game)) }
            .onFailure { log.warn("Could not keep which game is running in {}", file, it) }
    }

    fun read(): RunningGame? {
        if (!Files.isRegularFile(file)) return null
        return runCatching { json.decodeFromString<RunningGame>(readUtf8(file)) }
            .onFailure { log.warn("Unreadable {}, ignoring it", file, it) }
            .getOrNull()
    }

    /** Forgets the game that ran as [process], and not one started since, which is the one to look for. */
    fun clear(process: GameProcess) {
        if (read()?.process != process) return
        runCatching { Files.deleteIfExists(file) }.onFailure { log.warn("Could not delete {}", file, it) }
    }
}

/**
 * Where the launch stands in an application that starts no game and runs over the data folder of one that does: the game
 * that was up as this was made is running until its process is gone. One started since is not seen.
 */
class LeftGame(dataDir: Path, scope: CoroutineScope, find: (GameProcess) -> LaunchHandle?) : LaunchStates {
    private val now = MutableStateFlow<LaunchState>(LaunchState.Idle)

    override val states: StateFlow<LaunchState> = now.asStateFlow()

    init {
        RunningGameFile(dataDir).read()?.let { find(it.process) }?.let { handle ->
            now.value = LaunchState.GameRunning(handle)
            val _ = scope.launch(Dispatchers.IO) {
                val _ = handle.awaitExit()
                now.value = LaunchState.Idle
            }
        }
    }
}
