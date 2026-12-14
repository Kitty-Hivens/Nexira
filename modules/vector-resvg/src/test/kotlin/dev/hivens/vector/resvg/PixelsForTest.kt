package dev.hivens.vector.resvg

import dev.hivens.vector.api.VectorAsk
import dev.hivens.vector.api.VectorLimits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * How a document's own size and a caller's ask become pixels, read without the library.
 *
 * This is the part of the provider that guards the machine, and it is pure arithmetic, so it is checked here
 * rather than against a render: the one case that matters is the one nobody can afford to run, a document
 * claiming a hundred thousand pixels a side.
 */
class PixelsForTest {

    @Test
    fun `a document with no ask is drawn at its own size, unscaled`() {
        val box = requireNotNull(pixelsFor(120f, 40f, VectorAsk()))
        assertEquals(120, box.width)
        assertEquals(40, box.height)
        assertEquals(1f, box.scaleX)
        assertEquals(1f, box.scaleY)
    }

    @Test
    fun `an ask for a size is the scale, since the library has no fit argument`() {
        val box = requireNotNull(pixelsFor(16f, 16f, VectorAsk(width = 32, height = 32)))
        assertEquals(32, box.width)
        assertEquals(32, box.height)
        assertEquals(2f, box.scaleX)
        assertEquals(2f, box.scaleY)
    }

    /** An icon given a box by the document that inlines it is squeezed into that box, which is what was asked. */
    @Test
    fun `a box of its own may be any shape`() {
        val box = requireNotNull(pixelsFor(16f, 16f, VectorAsk(width = 48, height = 12)))
        assertEquals(48, box.width)
        assertEquals(12, box.height)
        assertEquals(3f, box.scaleX)
        assertEquals(0.75f, box.scaleY)
    }

    /**
     * The one case the whole type exists for. Measured against the library: drawn at the size it asks for, this
     * document took twenty seven seconds and produced nothing. Capped, under two tenths of a second.
     */
    @Test
    fun `a document asking for a hundred thousand pixels is drawn smaller, not refused`() {
        val box = requireNotNull(pixelsFor(100_000f, 100_000f, VectorAsk()))
        assertEquals(4096, box.width)
        assertEquals(4096, box.height)
        assertTrue(box.scaleX < 0.05f, "scaled down to fit, was ${box.scaleX}")
    }

    /** The cap takes the box as one shape, so a wide picture shrinks instead of being squashed. */
    @Test
    fun `the cap keeps the ratio`() {
        val box = requireNotNull(pixelsFor(8000f, 2000f, VectorAsk(limits = VectorLimits(maxEdge = 1000))))
        assertEquals(1000, box.width)
        assertEquals(250, box.height)
    }

    @Test
    fun `a document that declares nothing usable is nobody's size to invent`() {
        assertNull(pixelsFor(0f, 40f, VectorAsk()))
        assertNull(pixelsFor(120f, 0f, VectorAsk()))
        assertNull(pixelsFor(Float.NaN, 40f, VectorAsk()))
        assertNull(pixelsFor(Float.POSITIVE_INFINITY, 40f, VectorAsk()))
        assertNull(pixelsFor(-10f, 40f, VectorAsk()))
    }

    /** Rounded up and never to nothing: a document a thousandth of a pixel tall is still a picture. */
    @Test
    fun `a tiny document is one pixel rather than none`() {
        val box = requireNotNull(pixelsFor(0.01f, 0.01f, VectorAsk()))
        assertEquals(1, box.width)
        assertEquals(1, box.height)
    }
}
