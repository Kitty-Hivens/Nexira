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
import dev.hivens.launch.api.loader.InstallerRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.LoggerFactory
import java.io.File
import java.io.IOException
import java.nio.file.Path
import java.util.TimeZone
import java.util.UUID
import java.util.jar.JarFile

/**
 * Runs a loader's official installer on a phone, in [InstallerService]'s process, on the Java [javaManager] provides.
 *
 * A phone cannot start a program from the application's files, so the installer is not run as `java -jar`: its jar
 * goes on the class path of a VM made in that process, and its own main class, read from the jar's manifest, is
 * started with `--installClient`. It downloads what it needs and writes into [installClient]'s folder as it does on a
 * desktop.
 */
class AndroidInstallerRunner(
    private val context: Context,
    private val javaManager: AndroidJavaManager,
) : InstallerRunner {

    private val log = LoggerFactory.getLogger(AndroidInstallerRunner::class.java)

    override suspend fun installClient(
        javaMajor: Int?,
        mcVersion: String,
        installer: Path,
        dotMinecraft: Path,
        loaderId: String,
    ) {
        val major = javaMajor ?: javaManager.detectJavaVersion(mcVersion)
        val home = javaManager.homeFor(major) ?: throw IOException("$loaderId installer runs on Java $major, which this device has no build of")
        val mainClass = mainClassOf(installer) ?: throw IOException("$loaderId installer ${installer.fileName} names no main class")
        val spec = LaunchSpec(
            javaHome = home.toString(),
            options = EMBEDDED_VM_OPTIONS + listOf(
                "-Djava.class.path=$installer",
                "-Djava.io.tmpdir=${context.cacheDir.absolutePath}",
                "-Duser.home=${context.filesDir.absolutePath}",
                "-Duser.dir=$dotMinecraft",
                "-Duser.timezone=${TimeZone.getDefault().id}",
                "-Dfile.encoding=UTF-8",
                // Its console path, the one --installClient takes, and nothing that reaches for a display.
                "-Djava.awt.headless=true",
                // The runtime image carries no jspawnhelper, should a processor start a program.
                "-Djdk.lang.Process.launchMechanism=FORK",
            ),
            mainClass = mainClass.replace('.', '/'),
            args = listOf("--installClient", dotMinecraft.toString()),
            environment = mapOf(
                "JAVA_HOME" to home.toString(),
                "HOME" to context.filesDir.absolutePath,
                "TMPDIR" to context.cacheDir.absolutePath,
            ),
            workDir = dotMinecraft.toString(),
        )
        log.info("{}: running installer {} on Java {}", loaderId, installer.fileName, major)
        var attempt = 0
        while (true) {
            val run = InstallerRun(context, spec)
            val code = run.await(loaderId)
            // The process of the installer before may still be on its way out, holding the VM it ran.
            if (code == GameIpc.EXIT_REFUSED && ++attempt < REFUSED_TRIES) {
                delay(REFUSED_WAIT_MS)
                continue
            }
            if (code != 0) throw IOException("$loaderId installer exited $code:\n${run.tail()}")
            return
        }
    }

    /** The main class the jar's manifest names. */
    private fun mainClassOf(jar: Path): String? =
        JarFile(jar.toFile()).use { it.manifest?.mainAttributes?.getValue("Main-Class") }?.trim()?.takeIf { it.isNotEmpty() }

    private companion object {
        const val REFUSED_TRIES = 5
        const val REFUSED_WAIT_MS = 1_000L
    }
}

/** One run of an installer in [InstallerService]: started on [await], its output kept for a failure to quote. */
private class InstallerRun(private val context: Context, private val spec: LaunchSpec) {
    private val log = LoggerFactory.getLogger(AndroidInstallerRunner::class.java)
    private val exit = CompletableDeferred<Int>()
    private val lines = ArrayDeque<String>()
    private var service: Messenger? = null

    private val thread = HandlerThread("installer-client").also { it.start() }
    private val handler = object : Handler(thread.looper) {
        override fun handleMessage(msg: Message) {
            when (msg.what) {
                GameIpc.MSG_LINE -> msg.data.getByteArray(GameIpc.KEY_LINE)?.let { line(String(it, Charsets.UTF_8)) }
                GameIpc.MSG_EXIT -> exit.complete(msg.arg1)
                else -> super.handleMessage(msg)
            }
        }
    }
    private val client = Messenger(handler)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val messenger = Messenger(binder).also { service = it }
            messenger.send(Message.obtain(null, GameIpc.MSG_START).apply {
                replyTo = client
                data = Bundle().apply { putString(GameIpc.KEY_SPEC, specFile.absolutePath) }
            })
        }

        // The process went without saying why, so the code is not known.
        override fun onServiceDisconnected(name: ComponentName) {
            exit.complete(LOST)
        }

        override fun onBindingDied(name: ComponentName) {
            exit.complete(LOST)
        }
    }

    private val specFile = File(context.filesDir, "launches/installer-${UUID.randomUUID()}.json")

    /** Runs the installer to its end and answers its code. Cancelled, it asks the installer to stop and waits a while for it. */
    suspend fun await(loaderId: String): Int {
        specFile.parentFile?.mkdirs()
        specFile.writeText(spec.toJson())
        try {
            if (!context.bindService(Intent(context, InstallerService::class.java), connection, Context.BIND_AUTO_CREATE)) return LOST
            return exit.await()
        } catch (e: CancellationException) {
            log.info("{}: install cancelled, stopping the installer", loaderId)
            val _ = runCatching { service?.send(Message.obtain(null, GameIpc.MSG_TERMINATE)) }
            withContext(NonCancellable) { withTimeoutOrNull(STOP_WAIT_MS) { exit.await() } }
            throw e
        } finally {
            val _ = runCatching { context.unbindService(connection) }
            val _ = runCatching { specFile.delete() }
            thread.quitSafely()
        }
    }

    /** The last lines it wrote. */
    fun tail(): String = synchronized(lines) { lines.joinToString("\n") }

    private fun line(text: String) {
        log.debug("[installer] {}", text)
        synchronized(lines) {
            lines.addLast(text)
            if (lines.size > TAIL) lines.removeFirst()
        }
    }

    private companion object {
        const val LOST = -1
        const val TAIL = 40
        const val STOP_WAIT_MS = 5_000L
    }
}
