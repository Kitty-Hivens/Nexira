package dev.hivens.video.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel

/** What the person chose about the pictures of all videos. Both are absent in a build whose engine has one way of drawing. */
object VideoKeys {
    /** Whether a video is opened with the quicker drawing, see [VideoEngine.open]. */
    val Quick: SourceKey<Boolean> = SourceKey("video.quick", ScopeLevel.App)

    /** Sets [Quick]. A video that is open keeps what it was opened with. */
    val SetQuick: CommandKey<Boolean> = CommandKey("video.quick.set", ScopeLevel.App)
}
