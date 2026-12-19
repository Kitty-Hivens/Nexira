package dev.hivens.nexira.host

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.system.Os
import android.util.Log
import java.io.File

/**
 * A loader's official installer, in a process of its own.
 *
 * Declared in the manifest as `:installer`. The installer is a jar with a main class, the same shape as the game, so it
 * runs the way the game does: a JVM made inside this process through [JvmHost], since an application cannot start one
 * as a program. Not the game's process: there is one JVM to a process and it cannot be made again, so an installer
 * there would leave a game that starts right after it with no VM to run on.
 *
 * Speaks the start, the output and the end of [GameIpc]. No surface, no input and no foreground: it runs while the
 * launcher waits for it on screen.
 */
class InstallerService : Service() {

    private val handler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            when (msg.what) {
                GameIpc.MSG_START -> start(msg.replyTo, msg.data.getString(GameIpc.KEY_SPEC))
                GameIpc.MSG_TERMINATE -> terminate()
                else -> super.handleMessage(msg)
            }
        }
    }

    private val messenger = Messenger(handler)

    /** One JVM per process: a second start is refused rather than attempted. */
    private var started = false

    override fun onBind(intent: Intent): IBinder = messenger.binder

    private fun start(client: Messenger?, specPath: String?) {
        if (client == null || specPath == null) return
        if (started) {
            client.send(Message.obtain(null, GameIpc.MSG_EXIT, GameIpc.EXIT_REFUSED, 0))
            return
        }
        started = true
        val spec = try {
            LaunchSpec.fromJson(File(specPath).readText())
        } catch (e: Exception) {
            Log.e(TAG, "unreadable installer spec $specPath", e)
            client.send(Message.obtain(null, GameIpc.MSG_EXIT, GameIpc.EXIT_UNREADABLE, 0))
            stopSelf()
            return
        }
        spec.environment.forEach { (name, value) -> Os.setenv(name, value, true) }
        spec.workDir?.let { JvmHost.enterDirectory(it) }

        val listener = object : JvmListener {
            override fun onLine(line: ByteArray) {
                val m = Message.obtain(null, GameIpc.MSG_LINE)
                m.data = Bundle().apply { putByteArray(GameIpc.KEY_LINE, line) }
                val _ = runCatching { client.send(m) }
            }

            override fun onExit(code: Int) {
                val _ = runCatching { client.send(Message.obtain(null, GameIpc.MSG_EXIT, code, 0)) }
            }
        }
        Thread(null, {
            val code = JvmHost.run(spec.javaHome, spec.options.toTypedArray(), spec.mainClass, spec.args.toTypedArray(), exitAfterMain = true, listener = listener)
            val _ = runCatching { client.send(Message.obtain(null, GameIpc.MSG_EXIT, code, 0)) }
            // The VM cannot be made again in this process, so the process goes with it.
            handler.postDelayed({ Process.killProcess(Process.myPid()) }, GRACE_AFTER_EXIT_MS)
        }, "installer-jvm-main", MAIN_THREAD_STACK).start()
    }

    private fun terminate() {
        if (!started) return
        JvmHost.requestExit()
        handler.postDelayed({
            Log.w(TAG, "the installer did not exit after the request, ending the process")
            Process.killProcess(Process.myPid())
        }, STOP_GRACE_MS)
    }

    private companion object {
        const val TAG = "NexiraInstaller"
        const val MAIN_THREAD_STACK = 8L shl 20
        const val GRACE_AFTER_EXIT_MS = 300L

        /** An installer has nothing to save: what it left half written is deleted by the resolver either way. */
        const val STOP_GRACE_MS = 2_000L
    }
}
