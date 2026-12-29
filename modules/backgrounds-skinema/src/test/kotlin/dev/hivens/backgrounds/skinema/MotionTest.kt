package dev.hivens.backgrounds.skinema

import dev.hivens.audio.skinema.SkinemaGate
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.Rasters
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Tag
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** What the decoder finds in a file, by its bytes and never by its name. */
@Tag("integration")
class MotionTest {

    @BeforeTest
    fun decoder() = assumeTrue(decoderLoads(), "no media natives on this machine")

    @Test
    fun `an animation moves`() = withFixture(ANIMATED_GIF, ".jpg") { assertEquals(Motion.Moves, motionOf(it)) }

    @Test
    fun `one frame stands, in a video's name as well`() {
        val png = checkNotNull(checkNotNull(Rasters.found).encodePng(Raster(8, 8, ByteArray(8 * 8 * 4) { -1 })))
        withFixture(Base64.getEncoder().encodeToString(png), ".mp4") { assertEquals(Motion.Stands, motionOf(it)) }
    }

    @Test
    fun `a picture only this decoder reads stands, and is decoded and scaled`() = withFixture(TGA_STILL, ".tga") { file ->
        assertEquals(Motion.Stands, motionOf(file))
        assertEquals(2, assertNotNull(stillOf(file, maxHeight = 0)).height)
        assertEquals(1, assertNotNull(stillOf(file, maxHeight = 1)).height)
    }

    @Test
    fun `what is no picture and no video is none, and so is a file that is gone`() {
        for (suffix in listOf(".mp4", ".mkv", ".xyz", "")) withFixture(NOT_AN_IMAGE, suffix) { assertEquals(Motion.None, motionOf(it), "suffix '$suffix'") }
        assertEquals(Motion.None, motionOf(Path.of("/nope/ghost.mp4")))
    }

    @Test
    fun `nothing is read while skinema is switched off`() = withFixture(ANIMATED_GIF, ".gif") { file ->
        SkinemaGate.enabled = false
        try {
            assertEquals(Motion.None, motionOf(file))
        } finally {
            SkinemaGate.enabled = true
        }
        assertEquals(Motion.Moves, motionOf(file))
    }

    private fun withFixture(base64: String, suffix: String, assert: (Path) -> Unit) {
        val file = Files.createTempFile("motion", suffix)
        try {
            val _ = Files.write(file, Base64.getDecoder().decode(base64))
            assert(file)
        } finally {
            val _ = Files.deleteIfExists(file)
        }
    }

    private companion object {
        /** 1x1, two frames. */
        const val ANIMATED_GIF =
            "R0lGODlhAQABAIEAAAAAAP///wAAAAAAACH/C05FVFNDQVBFMi4wAwEAAAAh+QQACgAAACwAAAAAAQABAAAIBAABBAQAIf" +
                "kEAQoAAQAsAAAAAAEAAQCB////AAAAAAAAAAAACAQAAQQEADs="

        /** 2x2 uncompressed TGA, a still format Skia carries no codec for. */
        const val TGA_STILL =
            "AAACAAAAAAAAAAAAAgACABgAHh7IHh7IHh7IHh7IAAAAAAAAAABUUlVFVklTSU9OLVhGSUxFLgA="

        /** Bytes no codec claims. */
        const val NOT_AN_IMAGE = "bm90IGFuIGltYWdlLCBub3QgYSB2aWRlbywganVzdCBieXRlcw=="
    }
}

/** Whether the decoder has its natives here, asked of a picture it reads for sure. */
internal fun decoderLoads(): Boolean {
    val file = Files.createTempFile("decoder", ".tga")
    return try {
        val _ = Files.write(file, Base64.getDecoder().decode("AAACAAAAAAAAAAAAAgACABgAHh7IHh7IHh7IHh7IAAAAAAAAAABUUlVFVklTSU9OLVhGSUxFLgA="))
        dev.hivens.skinema.libav.VideoDecoder.open(file).use { it.nextFrame() != null }
    } catch (_: Throwable) {
        false
    } finally {
        val _ = Files.deleteIfExists(file)
    }
}
