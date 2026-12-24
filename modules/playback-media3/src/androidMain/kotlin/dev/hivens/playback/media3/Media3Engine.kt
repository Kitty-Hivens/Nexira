package dev.hivens.playback.media3

import android.os.HandlerThread
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackEngine
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackWant

/** Found by the playback API through its service registration, so nothing names it. */
class Media3Engine : PlaybackEngine {
    /** Every call into a Media3 player comes from the thread it was made on, which is this one for all of them. */
    private val thread by lazy { HandlerThread("nexira-playback").also { it.start() } }

    override fun open(source: PlaybackSource, want: PlaybackWant): Playback =
        Media3Playback(checkNotNull(EngineContext.application) { "the application has not started" }, thread.looper, source, want)
}
