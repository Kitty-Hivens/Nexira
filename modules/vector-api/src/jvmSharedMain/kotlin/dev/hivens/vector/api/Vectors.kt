package dev.hivens.vector.api

import dev.hivens.module.ApiVersion
import java.util.ServiceLoader

/** The vector API: [Vectors] rasterises a vector document, with [VectorAsk], [VectorLimits] and [VectorRaster]. */
object VectorApi {
    const val ID: String = "nexira.vector.api"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.vectorApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

/**
 * Rasterises vector documents: bytes in, pixels out. No renderer type crosses the contract. No thread is assumed: each
 * call is pure work, so keep large documents off the drawing thread.
 */
interface Vectors {

    /**
     * [document] drawn as [ask] says, or null for an unreadable document, one without a size to fall back on, or one
     * over [VectorLimits]. Never throws. The provider logs the cause.
     */
    fun rasterise(document: ByteArray, ask: VectorAsk = VectorAsk()): VectorRaster?

    companion object {

        /** The provider on the class path, or null where the assembly brings none. Callers handle null. */
        val found: Vectors? by lazy {
            ServiceLoader.load(Vectors::class.java, Vectors::class.java.classLoader).firstOrNull()
        }
    }
}
