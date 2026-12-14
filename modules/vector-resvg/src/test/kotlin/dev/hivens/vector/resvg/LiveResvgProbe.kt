package dev.hivens.vector.resvg

import dev.hivens.vector.api.VectorAsk
import dev.hivens.vector.api.VectorLimits
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What the library really does, which only the library can say.
 *
 * Arithmetic can be checked anywhere. That a badge's nested icon draws, that its words draw, that a malicious
 * document is refused by the renderer rather than by us, and that the pixels come out premultiplied in the
 * order the contract promises, are answers nothing but resvg has.
 *
 * Opt-in, as the other live probes here are, since what it asks of a machine is a library rather than a
 * source file. What it draws through is whatever [ResvgLibrary] answers with: this build's own bundle, or
 * the one NEXIRA_RESVG_LIBRARY names, which is how the natives workflow holds a freshly built binary to this
 * very suite before it is uploaded.
 *
 * ```
 * NEXIRA_RESVG_PROBE=1 ./gradlew :modules:vector-resvg:test --tests '*LiveResvgProbe' -i
 * ```
 */
class LiveResvgProbe {

    private val vectors = ResvgVectors()

    private fun skip(): Boolean = System.getenv("NEXIRA_RESVG_PROBE") == null

    @Test
    fun `a plain document draws at the size it declares, as premultiplied RGBA`() {
        if (skip()) return
        val svg = """<svg xmlns="http://www.w3.org/2000/svg" width="10" height="4"><rect width="10" height="4" fill="#ff0000"/></svg>"""
        val raster = assertNotNull(vectors.rasterise(svg.toByteArray()), "the library drew nothing")
        assertEquals(10, raster.width)
        assertEquals(4, raster.height)
        assertEquals(10 * 4 * 4, raster.pixels.size)
        // Opaque red, in R G B A order. Premultiplied and opaque are the same bytes, which is why the next
        // test uses a half-transparent fill to tell the two apart.
        val pixel = raster.pixelAt(0, 0)
        assertEquals(255, pixel.r)
        assertEquals(0, pixel.g)
        assertEquals(0, pixel.b)
        assertEquals(255, pixel.a)
    }

    /**
     * Premultiplied, said by the one case where it shows: red at half alpha is 128 in the red channel when the
     * alpha is already in it, and 255 when it is not. Handing straight alpha to something expecting
     * premultiplied is what darkens every antialiased edge, and nothing else in a picture says which it got.
     */
    @Test
    fun `the pixels carry their alpha already in them`() {
        if (skip()) return
        val svg = """<svg xmlns="http://www.w3.org/2000/svg" width="4" height="4"><rect width="4" height="4" fill="#ff0000" fill-opacity="0.5"/></svg>"""
        val raster = assertNotNull(vectors.rasterise(svg.toByteArray()))
        val pixel = raster.pixelAt(2, 2)
        assertTrue(pixel.a in 120..135, "half alpha, was ${pixel.a}")
        assertTrue(pixel.r in 120..135, "premultiplied red at half alpha, was ${pixel.r}")
    }

    /**
     * A badge with an icon inlined as a data URI, which is the case the whole renderer was changed for.
     *
     * The launcher used to rewrite such a document itself, rasterising the inner picture and putting it back as
     * a PNG, because the old renderer drew an inlined SVG as a blank square. Both spellings of the attribute
     * occur in the wild and both are checked.
     */
    @Test
    fun `a document inlined into another draws, by either spelling`() {
        if (skip()) return
        val inner = """<svg xmlns="http://www.w3.org/2000/svg" width="16" height="16"><circle cx="8" cy="8" r="7" fill="#00ff00"/></svg>"""
        val data = "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(inner.toByteArray())
        val outer = """
            <svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="64" height="32">
              <image x="0" y="8" width="16" height="16" xlink:href="$data"/>
              <image x="32" y="8" width="16" height="16" href="$data"/>
            </svg>
        """.trimIndent()
        val raster = assertNotNull(vectors.rasterise(outer.toByteArray()))
        assertTrue(raster.pixelAt(8, 16).g > 200, "the icon named with xlink:href did not draw")
        assertTrue(raster.pixelAt(40, 16).g > 200, "the icon named with href did not draw")
    }

    /** The font setup is the trap: shapes draw and text vanishes, silently, when a generic family is unmatched. */
    @Test
    fun `text draws at all on this machine`() {
        if (skip()) return
        assertTrue(Resvg.loaded?.drawsText == true, "resvg matched no font, so no vector picture here has words")
    }

    /**
     * What a malicious document costs. Measured through the command line before this was written: the `use`
     * bomb is refused by the library in a tenth of a second, and the document that claims a hundred thousand
     * pixels a side is harmless only because the buffer is ours.
     */
    @Test
    fun `a bomb is refused by the library and a giant document is drawn small`() {
        if (skip()) return
        val bomb = buildString {
            append("""<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="64" height="64">""")
            append("""<g id="g0"><rect width="8" height="8" fill="#0a0"/></g>""")
            for (i in 1 until 30) append("""<g id="g$i"><use xlink:href="#g${i - 1}"/><use xlink:href="#g${i - 1}" x="1"/></g>""")
            append("""<use xlink:href="#g29"/></svg>""")
        }
        assertNull(vectors.rasterise(bomb.toByteArray()), "half a billion shapes should be refused")

        val giant = """<svg xmlns="http://www.w3.org/2000/svg" width="100000" height="100000"><rect width="100000" height="100000" fill="#f0f"/></svg>"""
        val started = System.nanoTime()
        val raster = assertNotNull(vectors.rasterise(giant.toByteArray()))
        val millis = (System.nanoTime() - started) / 1_000_000
        assertEquals(4096, raster.width)
        assertTrue(millis < 5_000, "drawn in ${millis}ms, which means the cap did not reach the library")
    }

    /**
     * A real shields.io badge, saved as served, which is the shape of SVG a pack description actually carries:
     * a size on the root with no viewBox, two flat rectangles, lettering, and a logo inlined as a data URI.
     *
     * The three counts below are what separates "the blocks were filled" from "the badge was drawn". The old
     * renderer could fail each of them on its own: no text at all with an unmatched family, and a blank square
     * where the logo goes, which it drew through a raster path.
     */
    @Test
    fun `a real badge draws its blocks, its lettering and its inlined logo`() {
        if (skip()) return
        val badge = checkNotNull(javaClass.getResourceAsStream("/svg/shields-badge.svg")) { "fixture missing" }
            .use { it.readBytes() }
        val raster = assertNotNull(vectors.rasterise(badge), "the badge did not draw at all")

        // The document says width="203.25" height="28"; a fractional edge rounds up.
        assertEquals(204, raster.width)
        assertEquals(28, raster.height)

        // A point inside the left rect, clear of the logo and the lettering.
        val label = raster.pixelAt(4, 4)
        assertEquals(0xba, label.r)
        assertEquals(0x74, label.g)
        assertEquals(0x3d, label.b)

        var lettering = 0
        for (y in 0 until raster.height) for (x in 0 until raster.width) {
            val p = raster.pixelAt(x, y)
            if (p.r > 200 && p.g > 200 && p.b > 200) lettering++
        }
        assertTrue(lettering > 100, "only $lettering near-white pixels, so the blocks drew and the words did not")

        var logo = 0
        for (y in 7 until 21) for (x in 9 until 23) {
            val p = raster.pixelAt(x, y)
            if (p.r > 200 && p.g > 200 && p.b > 200) logo++
        }
        assertTrue(logo > 20, "only $logo lit pixels where the logo goes, so it was dropped rather than drawn")
    }

    @Test
    fun `bytes that are not a document, and documents over the limits, are null`() {
        if (skip()) return
        assertNull(vectors.rasterise("not an svg at all".toByteArray()))
        assertNull(vectors.rasterise(ByteArray(0)))
        val tiny = """<svg xmlns="http://www.w3.org/2000/svg" width="4" height="4"/>"""
        assertNull(vectors.rasterise(tiny.toByteArray(), VectorAsk(limits = VectorLimits(maxSourceBytes = 4))))
    }

    /** One pixel as four whole numbers, in the order the contract names them. */
    private fun dev.hivens.vector.api.VectorRaster.pixelAt(x: Int, y: Int): Pixel {
        val at = (y * width + x) * 4
        return Pixel(
            r = pixels[at].toInt() and 0xFF,
            g = pixels[at + 1].toInt() and 0xFF,
            b = pixels[at + 2].toInt() and 0xFF,
            a = pixels[at + 3].toInt() and 0xFF,
        )
    }

    private data class Pixel(val r: Int, val g: Int, val b: Int, val a: Int)
}
