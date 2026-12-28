package dev.hivens.skinema.picture

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.painter.Painter
import dev.hivens.skinema.compose.RgbaPixels
import dev.hivens.skinema.compose.VideoFrameHolder
import dev.hivens.skinema.libav.MediaInput
import dev.hivens.skinema.player.VideoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * The picture of [player] as a [painter], taken frame by frame while somebody runs [follow]. One to a player, which hands
 * each frame to one reader. Made on any thread and closed on any, by whoever made it, and the player is not closed with it.
 */
class PlayerPicture private constructor(val player: VideoPlayer) : AutoCloseable {
    private val frames = VideoFrameHolder()

    /** Held over a frame being drawn and over the teardown, never while a frame is copied. */
    private val drawing = Any()
    private var closed = false
    private var stamp by mutableIntStateOf(0)
    private var measured: MediaInput? = null

    /** The size as it is seen, a turned clip's sides swapped, or null before the first frame. */
    var size: Size? by mutableStateOf(null)
        private set

    /** Draws the frame on screen over the whole of its bounds, and nothing before the first. A new frame asks for a draw and no composition. */
    val painter: Painter = object : Painter() {
        override val intrinsicSize: Size get() = size ?: Size.Unspecified
        override fun DrawScope.onDraw() = drawFrame()
    }

    /**
     * Takes the frames until it is cancelled or the player has no more. The next is taken after the window has drawn the one
     * before, which [drawn] is told the time of: the window is drawn as often as there is a frame, and one that does not draw
     * takes none, by which the player knows that nobody looks.
     */
    suspend fun follow(drawn: suspend (Long) -> Unit = {}) {
        while (true) {
            val change = player.changeCount
            if (withContext(copies) { take() }) {
                measure()
                stamp++
                drawn(withFrameNanos { it })
                continue
            }
            if (player.state is VideoPlayer.State.Failed || player.state == VideoPlayer.State.Closed) return
            // Drawn, and nothing new behind it. A take is worth making again only once something has changed.
            do {
                val now = runInterruptible(waits) { player.awaitChange(change, WAIT_NANOS) }
            } while (now == change)
        }
    }

    /** The pixels of the frame on screen as they are stored, not turned, or null before the first. */
    suspend fun pixels(): RgbaPixels? = withContext(copies) { copied() }

    override fun close() {
        synchronized(this) {
            synchronized(drawing) {
                if (closed) return
                closed = true
                frames.close()
            }
        }
    }

    @Synchronized
    private fun take(): Boolean = !closed && frames.update(player)

    @Synchronized
    private fun copied(): RgbaPixels? = if (closed) null else frames.copyPixels()

    /** Once a file, since the holder tells its size with the pixels alone. */
    private suspend fun measure() {
        val source = player.source
        if (measured == source) return
        val frame = pixels() ?: return
        measured = source
        size = if (player.rotationDegrees % 180 == 0) Size(frame.width.toFloat(), frame.height.toFloat()) else Size(frame.height.toFloat(), frame.width.toFloat())
    }

    private fun DrawScope.drawFrame(): Unit = synchronized(drawing) {
        // Read as it draws, so that a new frame asks for a draw.
        val _ = stamp
        if (closed) return
        val frame = frames.frameForDraw() ?: return
        val turn = player.rotationDegrees
        // The frame lies as it was stored, inside a turned scope.
        val stored = if (turn % 180 == 0) size else Size(size.height, size.width)
        val rect = Rect(Offset(center.x - stored.width / 2f, center.y - stored.height / 2f), stored)
        rotate(turn.toFloat()) { with(frame) { drawInto(rect) } }
    }

    companion object {
        /**
         * In a snapshot of its own. A state made outside of any cannot be read by a composition that was under way by then,
         * and a player opened on another thread comes in the middle of one.
         */
        operator fun invoke(player: VideoPlayer): PlayerPicture = Snapshot.withMutableSnapshot { PlayerPicture(player) }

        /** How long one wait lasts before it is taken again. A change ends it at once. */
        private const val WAIT_NANOS = 1_000_000_000L

        private val copies = Dispatchers.IO.limitedParallelism(4, "skinema-frames")

        /** Each holds a thread while its player has nothing new, so they are not counted against the rest of the IO. */
        private val waits = Dispatchers.IO.limitedParallelism(256, "skinema-waits")
    }
}
