package dev.hivens.vector.resvg

import dev.hivens.vector.api.VectorAsk
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemoryLayout
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_FLOAT
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.invoke.MethodHandle
import kotlin.math.ceil
import kotlin.math.min

internal val ADDRESS_LAYOUT = ADDRESS
internal val FLOAT_LAYOUT = JAVA_FLOAT

/** Two floats, as `resvg_size` comes back by value. */
internal val SIZE_LAYOUT: MemoryLayout = MemoryLayout.structLayout(JAVA_FLOAT, JAVA_FLOAT)

/** Six floats, as `resvg_transform` goes in by value. */
internal val TRANSFORM_LAYOUT: MemoryLayout =
    MemoryLayout.structLayout(JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT, JAVA_FLOAT)

/**
 * The calls themselves, resolved when something first asks for a picture.
 *
 * Which library answers is [ResvgLibrary]'s question: a path somebody named, the bundle this build carries,
 * or the copy the machine has.
 */
internal object Calls {

    private val linker: Linker = Linker.nativeLinker()

    private val library: SymbolLookup = ResvgLibrary.open()
        ?: throw UnsatisfiedLinkError("no resvg library: ${ResvgLibrary.lookedIn()}")

    val optionsCreate: MethodHandle = handle("resvg_options_create", FunctionDescriptor.of(ADDRESS))
    val loadSystemFonts: MethodHandle = handle("resvg_options_load_system_fonts", FunctionDescriptor.ofVoid(ADDRESS))
    val setSansSerif: MethodHandle = family("resvg_options_set_sans_serif_family")
    val setSerif: MethodHandle = family("resvg_options_set_serif_family")
    val setMonospace: MethodHandle = family("resvg_options_set_monospace_family")
    val setCursive: MethodHandle = family("resvg_options_set_cursive_family")
    val setFantasy: MethodHandle = family("resvg_options_set_fantasy_family")

    /** `int32_t resvg_parse_tree_from_data(const char*, uintptr_t, const resvg_options*, resvg_render_tree**)`. */
    val parse: MethodHandle =
        handle("resvg_parse_tree_from_data", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS, ADDRESS))

    /** `resvg_size resvg_get_image_size(const resvg_render_tree*)`, which returns a struct, so it takes an allocator. */
    val imageSize: MethodHandle = handle("resvg_get_image_size", FunctionDescriptor.of(SIZE_LAYOUT, ADDRESS))

    /** `void resvg_render(const resvg_render_tree*, resvg_transform, uint32_t, uint32_t, char*)`. */
    val render: MethodHandle =
        handle("resvg_render", FunctionDescriptor.ofVoid(ADDRESS, TRANSFORM_LAYOUT, JAVA_INT, JAVA_INT, ADDRESS))

    val treeDestroy: MethodHandle = handle("resvg_tree_destroy", FunctionDescriptor.ofVoid(ADDRESS))

    private fun family(name: String): MethodHandle = handle(name, FunctionDescriptor.ofVoid(ADDRESS, ADDRESS))

    private fun handle(name: String, type: FunctionDescriptor): MethodHandle =
        linker.downcallHandle(library.find(name).orElseThrow { NoSuchElementException(name) }, type)
}

/**
 * How many pixels a document is drawn at, and what it is scaled by to get there.
 *
 * [scaleX] and [scaleY] are apart because a caller may ask for a box of its own: an icon inlined into a badge
 * is given one by the outer document, and squeezing it to that box is what the outer document asked for.
 */
internal data class Box(val width: Int, val height: Int, val scaleX: Float, val scaleY: Float)

/**
 * The box [ask] means for a document that declares [declaredWidth] by [declaredHeight], or null where it
 * declares nothing to go on.
 *
 * Nothing is invented. A document with no usable size of its own and a caller that named none is a picture
 * nobody has stated the size of, and guessing one is what put a blank page-wide block in a description before.
 *
 * The cap is applied to the box as ONE shape, after the ask: capping each edge on its own squashed a wide icon
 * instead of shrinking it. And it is applied last, so that a document asking for a hundred thousand pixels is
 * refused nothing and simply drawn smaller.
 */
internal fun pixelsFor(declaredWidth: Float, declaredHeight: Float, ask: VectorAsk): Box? {
    if (!declaredWidth.isFinite() || !declaredHeight.isFinite() || declaredWidth <= 0f || declaredHeight <= 0f) return null
    val wantedW = if (ask.width > 0) ask.width.toFloat() else declaredWidth
    val wantedH = if (ask.height > 0) ask.height.toFloat() else declaredHeight
    val cap = ask.limits.maxEdge.toFloat()
    val shrink = min(1f, cap / maxOf(wantedW, wantedH))
    val width = ceil((wantedW * shrink).toDouble()).toInt().coerceAtLeast(1)
    val height = ceil((wantedH * shrink).toDouble()).toInt().coerceAtLeast(1)
    return Box(width, height, width / declaredWidth, height / declaredHeight)
}
