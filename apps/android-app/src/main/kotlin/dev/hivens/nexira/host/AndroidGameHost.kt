package dev.hivens.nexira.host

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.util.Log
import dev.hivens.launch.LauncherLogType
import dev.hivens.launch.LaunchError
import dev.hivens.launch.LaunchHandle
import dev.hivens.launch.GameLaunch
import dev.hivens.launch.ProcessLogHandler
import dev.hivens.launch.GameHost
import dev.hivens.launch.PackPrepBlocked
import dev.hivens.launch.PreparedRuntime
import dev.hivens.launch.RuntimeRequest
import kotlinx.coroutines.CompletableDeferred
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Path
import java.util.Properties
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue

/**
 * Runs the game on a JVM this application ships, in a process of its own.
 *
 * Where the JVM comes from is [javaHome]'s business: it answers with the directory of
 * the runtime for a Java major, fetching it if need be, or null when no build exists for
 * that major. A pack that wants such a major is refused with the reason instead of being
 * started on the wrong one.
 */
class AndroidGameHost(
    private val context: Context,
    private val javaHome: suspend (major: Int, onProgress: (String) -> Unit) -> Path?,
) : GameHost {

    override suspend fun prepare(request: RuntimeRequest, onLog: (String, LauncherLogType) -> Unit): PreparedRuntime {
        val home = javaHome(request.javaMajor) { onLog(it, LauncherLogType.INFO) }
            ?: throw PackPrepBlocked(LaunchError.Internal("android-java-${request.javaMajor}-unavailable"))
        onLog("Java ${request.javaMajor} from $home", LauncherLogType.INFO)
        return AndroidRuntime(context.applicationContext, home, request.javaMajor)
    }
}

private class AndroidRuntime(
    private val context: Context,
    private val home: Path,
    override val javaMajor: Int,
) : PreparedRuntime {

    override val description: String get() = home.toString()

    override fun start(
        launch: GameLaunch,
        workDir: Path,
        boundLaunch: Boolean,
        onLog: (String, LauncherLogType) -> Unit,
        onDrained: () -> Unit,
        afterExit: () -> Unit,
    ): LaunchHandle {
        // A game that carries the host core library draws a window, and the window is a screen of ours. The libraries
        // are wherever the launcher put the natives: on the library path, or where LWJGL is told to look.
        val nativeDirs = launch.libraryDirectories().map(::File)
        fun nativeLibrary(name: String): File? = nativeDirs.map { File(it, name) }.firstOrNull { it.isFile }
        val host = nativeLibrary("libnxhost.so")
        if (host != null) turnOffForgeSplash(launch, workDir)
        val touchController = if (host != null) TouchControllerLink.open(context) else null
        GameSession.touchControllerOpened(touchController)
        val packOptions = launch.embeddedVmOptions()
        val spec = LaunchSpec(
            javaHome = home.toString(),
            // What this platform needs of the VM comes first, so what the pack passes wins
            // where the two name the same flag.
            options = EMBEDDED_VM_OPTIONS + listOf(
                "-Djava.io.tmpdir=${context.cacheDir.absolutePath}",
                "-Duser.home=${context.filesDir.absolutePath}",
                "-Duser.dir=$workDir",
                // Android keeps the zone in a setting and the JVM looks for it in files a phone does not have
                "-Duser.timezone=${TimeZone.getDefault().id}",
            ) + (if (host != null) windowGameOptions(packOptions) else emptyList()) + packOptions,
            mainClass = launch.mainClass.replace('.', '/'),
            args = launch.gameArgs,
            hostLibrary = host?.absolutePath,
            // The core first: the stand-ins for GLFW and SDL depend on it by name
            preload = listOfNotNull(host?.absolutePath, nativeLibrary("libMobileGL.so")?.absolutePath, nativeLibrary("libSimpleFPEWrapper.so")?.absolutePath),
            environment = mapOf(
                "JAVA_HOME" to home.toString(),
                "HOME" to context.filesDir.absolutePath,
                "TMPDIR" to context.cacheDir.absolutePath,
            ) + (if (host != null) WINDOW_GAME_ENVIRONMENT else emptyMap())
                + (if (touchController != null) mapOf(TouchControllerLink.SOCKET_VARIABLE to touchController.socketName) else emptyMap()),
            workDir = workDir.toString(),
        )
        val specFile = File(context.filesDir, "launches/${UUID.randomUUID()}.json").apply {
            parentFile?.mkdirs()
            writeText(spec.toJson())
        }
        Log.i(TAG, "launch spec ${specFile.name}: ${spec.options.size} VM options, main ${spec.mainClass}")

        val output = QueueInputStream()
        ProcessLogHandler().attachStreams(output, EMPTY, onLog, onDrained)
        if (host != null) {
            context.startActivity(Intent(context, GameActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        return ServiceLaunchHandle(context, specFile, output, afterExit).also { it.connect() }
    }

    /**
     * The splash of Forge on LWJGL 2 draws on its own thread through a second, hidden window, and GLFW here has the one
     * window the surface is, so it cannot work on a phone whatever the pack says. Forge writes `enabled=true` into the
     * file itself on every start, so the key is set again for every launch and the file's other keys are kept.
     *
     * A file that cannot be written is logged and the game starts anyway: the splash is the game's to fail on.
     */
    private fun turnOffForgeSplash(launch: GameLaunch, workDir: Path) {
        if (launch.mainClass !in FORGE_WITH_SPLASH) return
        val splash = workDir.resolve("config").resolve("splash.properties").toFile()
        try {
            val properties = Properties()
            if (splash.isFile) splash.inputStream().use { properties.load(it) }
            if (properties.getProperty("enabled") == "false") return
            properties.setProperty("enabled", "false")
            splash.parentFile?.mkdirs()
            splash.outputStream().use { properties.store(it, null) }
        } catch (e: IOException) {
            Log.w(TAG, "the Forge splash could not be turned off in $splash", e)
        }
    }

    private fun windowGameOptions(packOptions: List<String>): List<String> = listOfNotNull(
        // The wrapper draws what a game before 1.17 asks for, and hands a context asking for the core profile to MobileGL
        "-Dorg.lwjgl.opengl.libname=libSimpleFPEWrapper.so",
        // The jars carry the hashes of the stock natives and these are built for this platform
        "-Dorg.lwjgl.util.NoHashChecks=true",
        // Java 8 starts with the parallel collector and the tuning below is for G1, the default from 9 on. A pack that
        // names a collector keeps it: the VM refuses to start with two.
        "-XX:+UseG1GC".takeIf { packOptions.none { selectsCollector(it) } },
        // A phone kills the game long before the heap is full, so what the VM keeps beside the heap counts as well:
        // remembered sets shrink with larger regions, a pack holds the same strings many times over, and the code
        // cache does not need to be able to reach its desktop size.
        "-XX:G1HeapRegionSize=8M",
        "-XX:+UseStringDeduplication",
        "-XX:ReservedCodeCacheSize=160M",
        // No jemalloc is built for bionic, and LWJGL reaches for it by default
        "-Dorg.lwjgl.system.allocator=system",
        // Asked of the VM directly because what it reads inside an app's cpuset can be fewer than the phone has
        "-XX:ActiveProcessorCount=${Runtime.getRuntime().availableProcessors()}",
        // 17 and older take the default from a locale an app process does not set
        "-Dfile.encoding=UTF-8",
        // This JDK is headless, and a loader or a mod that opens a dialog should hear so instead of failing to link
        "-Djava.awt.headless=true",
        // The runtime image carries no jspawnhelper, the default way to start a child process
        "-Djdk.lang.Process.launchMechanism=FORK",
        // Loaders that draw their own window before the game does would need a second surface
        "-Dfml.earlyprogresswindow=false",
        "-Dloader.disable_forked_guis=true",
    )

    private companion object {
        const val TAG = "NexiraHost"

        val EMPTY: InputStream = object : InputStream() { override fun read(): Int = -1 }

        val WINDOW_GAME_ENVIRONMENT = mapOf(
            "SFPEW_EGL" to "libMobileGL.so",
            // The wrapper asks MobileGL for a core context, and in a strict one binding a deleted name is an error.
            // Minecraft before 1.17 deletes each texture name it was just given before its first bind, so without
            // this every texture lands in the one object that happens to be bound.
            "MOBILEGL_RELAXED_SEMANTICS" to "1",
        )
        val FORGE_WITH_SPLASH = setOf("net.minecraft.launchwrapper.Launch", "top.outlands.foundation.boot.Foundation")

        private val COLLECTOR_FLAG = Regex("""-XX:\+Use[A-Za-z]+GC""")

        fun selectsCollector(option: String): Boolean = COLLECTOR_FLAG.matches(option)
    }
}

/**
 * The game as the launcher holds it: a connection to the process it runs in.
 *
 * Output arrives as messages and is fed to the log handler through [output]; the end
 * arrives as a message with the code, or as the connection dropping, which is what a
 * process that was killed looks like.
 */
private class ServiceLaunchHandle(
    private val context: Context,
    private val specFile: File,
    private val output: QueueInputStream,
    private val afterExit: () -> Unit,
) : LaunchHandle {

    private val exit = CompletableDeferred<Int>()
    @Volatile private var service: Messenger? = null

    /** Whether the game was asked to end. Written before [service] is read, and read after START is sent. */
    @Volatile private var ended = false

    // Not the main thread: a message carrying a line is handed to a stream a reader
    // drains at its own pace, and a full buffer must not stop the application.
    private val thread = HandlerThread("game-client").also { it.start() }
    private val handler = object : Handler(thread.looper) {
        override fun handleMessage(msg: Message) {
            when (msg.what) {
                GameIpc.MSG_LINE -> msg.data.getByteArray(GameIpc.KEY_LINE)?.let { output.write(it) }
                GameIpc.MSG_EXIT -> finish(msg.arg1)
                GameIpc.MSG_CURSOR_MODE -> GameSession.cursorModeChanged(msg.arg1)
                else -> super.handleMessage(msg)
            }
        }
    }
    private val client = Messenger(handler)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val messenger = Messenger(binder).also { service = it }
            val start = Message.obtain(null, GameIpc.MSG_START).apply {
                replyTo = client
                data = Bundle().apply { putString(GameIpc.KEY_SPEC, specFile.absolutePath) }
            }
            if (ended) {
                val _ = runCatching { messenger.send(Message.obtain(null, GameIpc.MSG_TERMINATE)) }
                return finish(STOPPED)
            }
            messenger.send(start)
            // Asked to end since the look above, the request went ahead of START, and a process that runs nothing ignores it.
            if (ended) {
                val _ = runCatching { messenger.send(Message.obtain(null, GameIpc.MSG_TERMINATE)) }
            }
            GameSession.connected(messenger)
        }

        override fun onServiceDisconnected(name: ComponentName) {
            // The process went without saying why, so the code is not known.
            finish(LOST)
        }

        override fun onBindingDied(name: ComponentName) = finish(LOST)
    }

    fun connect() {
        val intent = Intent(context, GameService::class.java)
        // Started as well as bound: only a foreground service keeps the game's process alive once the screen is left.
        // Refused when the launcher is not in front, and then the game still runs for as long as Android lets it.
        try {
            val _ = context.startForegroundService(intent)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "the game runs without a foreground service", e)
        }
        val bound = context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        if (!bound) finish(LOST)
    }

    private fun finish(code: Int) {
        if (!exit.complete(code)) return
        GameSession.ended()
        output.close()
        val _ = runCatching { context.unbindService(connection) }
        val _ = runCatching { specFile.delete() }
        thread.quitSafely()
    }

    override suspend fun awaitExit(): Int {
        val code = exit.await()
        afterExit()
        return code
    }

    override fun terminate() {
        ended = true
        val _ = runCatching { service?.send(Message.obtain(null, GameIpc.MSG_TERMINATE)) }
    }

    /** The game has no console to type into on a phone. */
    override val stdin: OutputStream = object : OutputStream() {
        override fun write(b: Int) = Unit
    }

    private companion object {
        const val TAG = "NexiraHost"
        const val LOST = -1
        const val STOPPED = 0
    }
}

/**
 * A stream of bytes that arrive in pieces from another thread, ending when it is
 * closed. [ProcessLogHandler] reads streams, and the game's output comes as messages.
 */
private class QueueInputStream : InputStream() {
    private val pieces = LinkedBlockingQueue<ByteArray>()
    private var current = ByteArray(0)
    private var at = 0

    @Volatile private var closed = false

    fun write(bytes: ByteArray) {
        // The line ended where the VM's output did; the handler splits on the newline.
        pieces.put(bytes + NEWLINE)
    }

    override fun close() {
        closed = true
        pieces.put(END)
    }

    override fun read(): Int {
        while (at >= current.size) {
            val next = pieces.take()
            if (next === END) {
                pieces.put(END) // a second reader must end as well
                return -1
            }
            current = next
            at = 0
        }
        return current[at++].toInt() and 0xFF
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val first = read()
        if (first < 0) return -1
        buffer[offset] = first.toByte()
        var n = 1
        while (n < length && at < current.size) buffer[offset + n++] = current[at++]
        return n
    }

    private companion object {
        val NEWLINE = byteArrayOf('\n'.code.toByte())
        val END = ByteArray(0)
    }
}
