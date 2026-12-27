package dev.hivens.launch

import dev.hivens.launch.LauncherLogType
import dev.hivens.launch.LaunchHandle
import dev.hivens.launch.GameLaunch
import java.nio.file.Path

/**
 * Where the game runs.
 *
 * What the pack needs and what the game is called with are the same on every
 * platform and are decided before this. What is not the same is the JVM itself: a
 * desktop host runs the game as a child process of a Java it finds or downloads, a
 * host on a phone embeds a JVM it ships. The launch service asks the host for a
 * runtime once it knows which Java major the pack declares, and starts the game
 * through the runtime it got back.
 */
interface GameHost {

    /**
     * The runtime the game will run on, provisioned if this host manages one.
     * Throws [PackPrepBlocked] when the launch must not go ahead with what exists.
     */
    suspend fun prepare(request: RuntimeRequest, onLog: (String, LauncherLogType) -> Unit): PreparedRuntime

    /** The game an earlier launcher started as [process], or null where it is over or games do not outlive the launcher here. */
    fun find(process: GameProcess): LaunchHandle? = null
}

data class RuntimeRequest(
    val javaMajor: Int,
    /** The instance's own Java, which beats everything else. Null or empty for none. */
    val pinnedJava: String?,
    /** A launch that will carry a session token. */
    val boundLaunch: Boolean,
)

interface PreparedRuntime {

    /** Names the runtime in the log, for a human. */
    val description: String

    /**
     * The major of the Java the game will run on, which is not the one asked for where the instance has a Java of its own.
     * Null where it cannot be told.
     */
    val javaMajor: Int?

    /** Whether the runtime starts with [args], as the runtime itself answers. False where this host has no way to ask it. */
    suspend fun accepts(args: List<String>): Boolean = false

    /**
     * Starts [launch] with [workDir] as the game directory. Output lines go to
     * [onLog], [onDrained] runs once both of the game's output streams have ended,
     * and [afterExit] once the game has exited.
     */
    fun start(
        launch: GameLaunch,
        workDir: Path,
        boundLaunch: Boolean,
        onLog: (String, LauncherLogType) -> Unit,
        onDrained: () -> Unit,
        afterExit: () -> Unit,
    ): LaunchHandle
}
