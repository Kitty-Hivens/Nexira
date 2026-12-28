package dev.hivens.skinema.picture

import androidx.compose.runtime.snapshots.Snapshot
import dev.hivens.skinema.libav.MediaInput
import dev.hivens.skinema.player.VideoPlayer
import org.junit.jupiter.api.Tag
import java.nio.file.Path
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertNull

@Tag("integration")
class PlayerPictureTest {
    @Test
    fun `a picture made on another thread is read by a composition that was under way before it`() {
        val underWay = Snapshot.takeSnapshot()
        val player = VideoPlayer(MediaInput.File(Path.of("missing.mp4")))
        try {
            lateinit var picture: PlayerPicture
            thread { picture = PlayerPicture(player) }.join()
            picture.use { underWay.enter { assertNull(it.size) } }
        } finally {
            underWay.dispose()
            player.close()
        }
    }
}
