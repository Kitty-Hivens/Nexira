package dev.hivens.nexira

import android.app.Activity
import android.content.ComponentName
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.nio.file.Paths

/**
 * Plays files through the shared player, to see the shared code run on a phone.
 *
 * Not the launcher. It exists so each shared module can be exercised on the device
 * before anything is built on top of it, and it logs what the player reports under
 * the tag NexiraProbe so a run can be read from logcat without touching the screen.
 * The player belongs to the application, so leaving this screen does not stop it.
 *
 * Intent extras: `files` is a comma separated list of paths to queue, `autoplay`
 * starts playing once they are queued.
 */
class ProbeActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var controller: MediaController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val player = checkNotNull((application as NexiraApp).channel()) { "this build has no player" }

        val status = TextView(this)
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(button("play") { player.run(PlayerCommand.Play) })
            addView(button("pause") { player.run(PlayerCommand.Pause) })
            addView(button("next") { player.run(PlayerCommand.Next) })
            addView(button("+10s") { player.run(PlayerCommand.SeekBy(10_000L)) })
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(32, 96, 32, 32)
                addView(status, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                addView(bar)
            },
        )

        scope.launch(Dispatchers.Main) {
            player.now.collect { playing ->
                val line = describe(playing)
                status.text = line
                Log.i(TAG, line)
            }
        }

        // Connecting is what binds the service and publishes the session; the screen
        // itself drives the player directly.
        val connecting = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java)))
            .buildAsync()
        connecting.addListener({ controller = connecting.get() }, mainExecutor)

        // Only for the start of this screen: it is made again when the system took it back, and a scenario that ran
        // once must not run a second time on the intent it was started with.
        val fresh = savedInstanceState == null
        if (fresh && intent.getBooleanExtra("vault", false)) Thread { VaultProbe.run(applicationContext) }.start()
        if (fresh && intent.getBooleanExtra("graph", false)) Thread { runCatching { GraphProbe.run(applicationContext) }.onFailure { Log.e(TAG, "graph probe failed", it) } }.start()
        intent.getStringExtra("host")?.takeIf { fresh }?.let { scenario -> Thread { runCatching { HostProbe.run(applicationContext, scenario, intent.getStringExtra("jdk")) }.onFailure { Log.e(TAG, "host probe failed", it) } }.start() }
        if (fresh && intent.getBooleanExtra("xodus", false)) Thread { runCatching { XodusProbe.run(applicationContext) }.onFailure { Log.e(TAG, "xodus probe failed", it) } }.start()

        val files = intent.getStringExtra("files")?.split(',')?.map { Paths.get(it.trim()) }
        if (files != null) {
            player.run(PlayerCommand.Open(files))
            if (intent.getBooleanExtra("autoplay", false)) player.run(PlayerCommand.Play)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        controller?.release()
        super.onDestroy()
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { action() }
    }

    private fun describe(playing: NowPlaying): String = with(playing) {
        "$status ${track?.title} / ${track?.artist} / ${track?.album} cover=${track?.picture?.bytes?.size} ${playhead.at(System.nanoTime())}/$durationMs jump ${playhead.jump}"
    }

    private companion object {
        const val TAG = "NexiraProbe"
    }
}
