package dev.hivens.vector.resvg

import dev.hivens.machine.OS
import dev.hivens.vector.api.VectorAsk
import dev.hivens.vector.api.VectorRaster
import dev.hivens.vector.api.Vectors
import org.slf4j.LoggerFactory
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.JAVA_BYTE

/**
 * resvg answering the vector contract.
 *
 * What it does in one line: parse the bytes, ask the document how large it says it is, decide the pixels from
 * that and the ask, and let the library draw into a buffer of ours. The buffer is the whole guard: a document
 * declaring a hundred thousand pixels a side took twenty seven seconds and produced nothing when drawn at the
 * size it asked for, and under two tenths of a second when drawn into four thousand. Everything else a
 * malicious document can try is guarded by the library: half a billion shapes out of two kilobytes of `use`
 * elements is refused outright, and a `use` naming its own ancestor is reported as a loop and drawn as nothing.
 *
 * A document that is not a document, or one over the limits, is null and never a throw. The bytes come from
 * wherever a description points.
 *
 * Answers null for everything where no library answered at all, and says so once. Nothing else stops: an
 * assembly whose bundle was left out, on a machine that carries no resvg either, draws no vector pictures,
 * which the contract allows for in as many words.
 */
class ResvgVectors : Vectors {

    override fun rasterise(document: ByteArray, ask: VectorAsk): VectorRaster? {
        if (document.isEmpty() || document.size > ask.limits.maxSourceBytes) return null
        val native = Resvg.loaded ?: return null
        return Arena.ofConfined().use { arena -> native.draw(arena, document, ask) }
    }
}

/**
 * The library itself: loaded once, with one options object for the process.
 *
 * One options object because the font database is in it and reading the system's fonts takes 23 ms, which is
 * not a thing to do per badge. It is immutable once built, and the library takes it as const.
 */
internal object Resvg {

    private val log = LoggerFactory.getLogger("dev.hivens.vector.resvg")

    /** The library and its options, or null where this machine has no resvg. */
    val loaded: Native? by lazy {
        runCatching { Native().also { it.drawsText } }
            .onFailure { log.info("No resvg answered, vector pictures are not drawn: {}", it.toString()) }
            .getOrNull()
    }

    /**
     * Which names a generic family resolves to, by system.
     *
     * Named explicitly because they must be: with no name set, the font database does not match `sans-serif`
     * and every run of text in the document VANISHES, with no warning and no error. Measured twice, once in the
     * spike and once against a badge whose text came out empty while its shapes drew.
     *
     * The first name is the usual one on a stock install of each system, and a name the machine does not have
     * leaves the text unresolved again, which is why [Native.drawsText] checks rather than trusts.
     */
    val families: List<String> = when {
        OS.isWindows -> listOf("Segoe UI", "Arial", "Tahoma")
        OS.isMacOS -> listOf("Helvetica Neue", "Helvetica", "Arial")
        else -> listOf("DejaVu Sans", "Noto Sans", "Liberation Sans", "Cantarell")
    }
}

/**
 * The twelve calls of resvg's C API this needs, bound by hand.
 *
 * Panama rather than a wrapper library, which is what libtray, libvault, libsound and libnotify already do
 * here. Two shapes are worth knowing about and both bind with plain descriptors: the size comes back BY VALUE
 * as two floats, so its handle takes an allocator, and the transform goes in by value as six, which is also
 * how the scale is applied since the library has no fit-to-size argument.
 */
internal class Native {

    private val arena: Arena = Arena.ofShared()
    private val options: MemorySegment

    init {
        options = Calls.optionsCreate.invoke() as MemorySegment
        check(options.address() != 0L) { "resvg would not make an options object" }
        // The order is load first, name second, and it is not a style choice. Naming the families first and
        // loading the database after resolves a generic name to the WRONG face without saying anything: the
        // spike put a serif heading in the monospace font that way and nothing in the output said why.
        Calls.loadSystemFonts.invoke(options)
        val family = arena.allocateFrom(Resvg.families.first())
        Calls.setSansSerif.invoke(options, family)
        Calls.setSerif.invoke(options, family)
        Calls.setMonospace.invoke(options, family)
        Calls.setCursive.invoke(options, family)
        Calls.setFantasy.invoke(options, family)
    }

    /**
     * Whether text actually draws, asked once and logged.
     *
     * The font trap above fails silently by its nature: the shapes of a badge draw, its words do not, and
     * nothing anywhere says a family went unmatched. So the provider asks itself the question that the trap
     * answers wrongly, by drawing a glyph on an empty ground and counting what landed.
     */
    val drawsText: Boolean by lazy {
        val probe = PROBE_DOCUMENT.toByteArray(Charsets.UTF_8)
        val raster = Arena.ofConfined().use { it -> draw(it, probe, VectorAsk(width = 32, height = 32)) }
        val drawn = raster != null && raster.pixels.any { it != 0.toByte() }
        if (!drawn) {
            log.warn(
                "resvg matched no font for '{}', so text in a vector picture will not be drawn. The shapes still are.",
                Resvg.families.first(),
            )
        }
        drawn
    }

    /** [document] drawn as [ask] says, in [arena]'s own memory, or null where the library would not take it. */
    fun draw(arena: Arena, document: ByteArray, ask: VectorAsk): VectorRaster? {
        val data = arena.allocate(document.size.toLong())
        MemorySegment.copy(document, 0, data, JAVA_BYTE, 0L, document.size)
        val out = arena.allocate(ADDRESS_LAYOUT)
        val code = Calls.parse.invoke(data, document.size.toLong(), options, out) as Int
        if (code != RESVG_OK) {
            log.debug("resvg refused a document with error {}", code)
            return null
        }
        val tree = out.get(ADDRESS_LAYOUT, 0L)
        try {
            val size = Calls.imageSize.invoke(arena, tree) as MemorySegment
            val declaredW = size.get(FLOAT_LAYOUT, 0L)
            val declaredH = size.get(FLOAT_LAYOUT, 4L)
            val box = pixelsFor(declaredW, declaredH, ask) ?: return null
            val pixmap = arena.allocate(box.width.toLong() * box.height.toLong() * 4L)
            Calls.render.invoke(tree, transform(arena, box.scaleX, box.scaleY), box.width, box.height, pixmap)
            return VectorRaster(box.width, box.height, pixmap.toArray(JAVA_BYTE))
        } finally {
            Calls.treeDestroy.invoke(tree)
        }
    }

    /**
     * The transform that scales the document to the pixels decided for it, which is how a size is asked for:
     * the library has no fit-to-size argument, so the scale IS the request.
     *
     * The six floats are a, b, c, d, e, f in that order, which is the ordinary 2D affine: a and d scale, b and
     * c skew, e and f move. Only the two scales are ever set here.
     */
    private fun transform(arena: Arena, scaleX: Float, scaleY: Float): MemorySegment {
        val t = arena.allocate(TRANSFORM_LAYOUT)
        t.set(FLOAT_LAYOUT, 0L, scaleX)
        t.set(FLOAT_LAYOUT, 4L, 0f)
        t.set(FLOAT_LAYOUT, 8L, 0f)
        t.set(FLOAT_LAYOUT, 12L, scaleY)
        t.set(FLOAT_LAYOUT, 16L, 0f)
        t.set(FLOAT_LAYOUT, 20L, 0f)
        return t
    }

    private companion object {
        private val log = LoggerFactory.getLogger("dev.hivens.vector.resvg")
        private const val RESVG_OK = 0

        /** A glyph on nothing, for [drawsText]. Deliberately a letter with ink in the middle of its box. */
        private const val PROBE_DOCUMENT =
            """<svg xmlns="http://www.w3.org/2000/svg" width="32" height="32"><text x="2" y="26" font-size="28" """ +
                """font-family="sans-serif" fill="#fff">H</text></svg>"""
    }
}
