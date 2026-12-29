package dev.hivens.nexira

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Keeps the player's session published, so the system can show a notification with
 * transport controls and playback can go on with the screen off.
 */
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob())
    private var player: ChannelSession? = null

    override fun onCreate() {
        super.onCreate()
        val channel = (application as NexiraApp).channel() ?: return
        val adapter = ChannelSession(channel.now, channel.run, scope)
        player = adapter
        session = MediaSession.Builder(this, adapter)
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    // What the home screen icon starts, so a tap brings the launcher's task forward instead of a second copy.
                    packageManager.getLaunchIntentForPackage(packageName) ?: Intent(this, NexiraActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    // The player is ours, built on SimpleBasePlayer, whose release Media3 marks unstable.
    @OptIn(UnstableApi::class)
    override fun onDestroy() {
        session?.release()
        session = null
        player?.release()
        player = null
        scope.cancel()
        super.onDestroy()
    }
}
