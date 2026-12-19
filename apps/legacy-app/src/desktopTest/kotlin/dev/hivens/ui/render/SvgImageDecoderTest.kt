package dev.hivens.ui.render

import coil3.decode.ImageSource
import dev.hivens.vector.api.VectorAsk
import dev.hivens.vector.api.VectorRaster
import dev.hivens.vector.api.Vectors
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okio.FileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * What the launcher's own half of drawing an SVG does, which after the renderer moved out is two things: it
 * recognises a document in a response, and it carries the pixels into the picture loader.
 *
 * Checked against a stand-in renderer and no library at all. What a document looks like drawn is the provider's
 * to answer and is checked there, against the real one, on a real badge.
 */
@Tag("integration")
class SvgImageDecoderTest {

    private val document = """<svg xmlns="http://www.w3.org/2000/svg" width="8" height="4"/>""".toByteArray()

    /** A renderer that answers one known raster, so the carrying can be checked without anything that draws. */
    private class Stand(private val raster: VectorRaster?) : Vectors {
        var asked: ByteArray? = null
        override fun rasterise(document: ByteArray, ask: VectorAsk): VectorRaster? {
            asked = document
            return raster
        }
    }

    private fun source(bytes: ByteArray): ImageSource =
        ImageSource(Buffer().write(bytes), FileSystem.SYSTEM)

    @Test
    fun `the bytes of the response reach the renderer, and its pixels reach the loader`() {
        val stand = Stand(VectorRaster(8, 4, ByteArray(8 * 4 * 4) { -1 }))
        val decoded = runBlocking { SvgImageDecoder(source(document), stand).decode() }
        assertEquals(document.toList(), stand.asked?.toList(), "the renderer was handed something else")
        val image = assertNotNull(decoded).image
        assertEquals(8, image.width)
        assertEquals(4, image.height)
    }

    @Test
    fun `a document the renderer will not take is no picture, not an empty one`() {
        val decoded = runBlocking { SvgImageDecoder(source(document), Stand(null)).decode() }
        assertNull(decoded)
    }

    @Test
    fun `a root tag is found behind a prolog`() {
        assertTrue(SvgImageDecoder.looksLikeSvg("""<?xml version="1.0"?><!-- a note --><svg xmlns="">""".toByteArray()))
        assertTrue(SvgImageDecoder.looksLikeSvg(document))
        assertFalse(SvgImageDecoder.looksLikeSvg("PNG image data".toByteArray()))
    }
}
