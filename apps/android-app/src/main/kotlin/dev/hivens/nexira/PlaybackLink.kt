package dev.hivens.nexira

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * Binds [PlaybackService] once something plays. The system starts it for a headset or a car only, and without it the music
 * has no notification and is stopped with the rest of the process soon after the launcher leaves the screen.
 */
class PlaybackLink(private val context: Context, private val now: Flow<NowPlaying>, scope: CoroutineScope) {

    /** Touched on the main thread alone. Kept while the service lives: letting go of it ends the service. */
    private var bound: ListenableFuture<MediaController>? = null

    init {
        val _ = scope.launch(Dispatchers.Main) {
            now.map { it.status == PlayerStatus.Playing }.distinctUntilChanged().collect { plays -> if (plays && bound == null) bind() }
        }
    }

    private fun bind() {
        val connecting = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java)))
            .setApplicationLooper(Looper.getMainLooper())
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    bound = null
                }
            })
            .buildAsync()
        bound = connecting
        connecting.addListener({
            try {
                val _ = connecting.get()
            } catch (e: Exception) {
                // The music plays on without its notification, and the next track to start asks again.
                log.warn("The playback service could not be bound", e)
                bound = null
            }
        }, context.mainExecutor)
    }

    private companion object {
        val log = LoggerFactory.getLogger(PlaybackLink::class.java)
    }
}
