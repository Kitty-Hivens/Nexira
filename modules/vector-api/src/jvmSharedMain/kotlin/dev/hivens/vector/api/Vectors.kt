package dev.hivens.vector.api

import dev.hivens.module.ApiVersion
import java.util.ServiceLoader

/**
 * The vector API: what a part compiles against to turn a vector document into pixels ([Vectors]), and what it
 * hands over and gets back ([VectorAsk], [VectorRaster], [VectorLimits]).
 *
 * A module built against it names [ID] and the version it was built against in its manifest, and the loader
 * refuses it where this launcher carries a version that does not serve that one.
 */
object VectorApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.vector.api"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes what is here.
     *
     * A module build stamps its manifest from the `nexira.vectorApi` Gradle property, which a test holds equal
     * to this.
     */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

/**
 * Turning a vector document into pixels, asked by whoever has the bytes and answered by whoever can draw them.
 *
 * It is a task of its own and not a part of keeping pictures: what a picture loader owns is where a picture
 * lives and who else may have it, and what this owns is what a document looks like once drawn. Whoever needs
 * pixels from a document asks this, the loader included.
 *
 * There is no renderer's own type anywhere in here, on purpose. One platform draws through a native library
 * and another through its own system one, so a type from either would make every reader compile against that
 * one and the split would be a split in name only. What crosses is bytes in and pixels out.
 *
 * Nothing here says which thread. A rasterising is pure work over a byte array: it opens nothing, draws into
 * no window and shares no state between calls, so it belongs wherever the caller wants to spend the time,
 * which for anything the size of a page is not the thread that draws.
 */
interface Vectors {

    /**
     * [document] drawn as [ask] says, or null where it cannot be: bytes that are not a document this
     * understands, a document that declares no size to fall back on, or one over [VectorLimits].
     *
     * Null and never a throw, because a document arrives from wherever a description points and being handed
     * something unreadable is the ordinary case rather than a fault. What went wrong is the provider's to log.
     */
    fun rasterise(document: ByteArray, ask: VectorAsk = VectorAsk()): VectorRaster?

    companion object {

        /**
         * What rasterises a vector document in this build, found on the class path, or null where the assembly
         * brought nothing that does.
         *
         * The API finds its own implementation, so a part that wants pixels names this and no renderer: which
         * one answers is decided by what the assembly carries, which is what makes it replaceable at all. A
         * provider registers itself as a service of this interface and is made the first time anything asks.
         *
         * Null rather than a throw: an assembly that brings no renderer draws no vector pictures and
         * everything else works, which every caller of this already has to handle.
         */
        val found: Vectors? by lazy {
            ServiceLoader.load(Vectors::class.java, Vectors::class.java.classLoader).firstOrNull()
        }
    }
}
