package dev.hivens.vector.api

import dev.hivens.module.ApiVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

@Tag("integration")
class VectorApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.vectorApi")) { "the build did not pass nexira.vectorApi" }
        assertEquals(VectorApi.VERSION, ApiVersion.parse(stamped))
    }

    /**
     * The one rule that keeps the renderers apart. A type from a renderer's own library here would make every
     * reader of a rasterised document compile against that library, and the split into providers would be a
     * split in name only.
     */
    @Test
    fun `nothing in the contract names a renderer's own library`() {
        val foreign = listOf("resvg", "jsvg", "org.jetbrains.skia", "androidx.compose", "android.graphics", "java.awt")
        val members = listOf(Vectors::class.java, VectorAsk::class.java, VectorRaster::class.java, VectorLimits::class.java)
            .flatMap { type -> type.declaredMethods.map { it.toGenericString() } + type.declaredFields.map { it.toGenericString() } }
        val wrong = members.filter { signature -> foreign.any { signature.contains(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the vector contract names $wrong")
    }

    /** Zero is the ask that means "as the document declares", so a default ask carries no size at all. */
    @Test
    fun `an ask with no size asks for the document's own, under the default limits`() {
        val ask = VectorAsk()
        assertEquals(0, ask.width)
        assertEquals(0, ask.height)
        assertEquals(VectorLimits.Default, ask.limits)
        assertEquals(4096, ask.limits.maxEdge)
        assertEquals(8L * 1024 * 1024, ask.limits.maxSourceBytes)
    }

    /**
     * A raster whose byte count does not match its size is a bug in the provider, and it is caught where the
     * raster is made rather than three layers later where the picture comes out striped.
     */
    @Test
    fun `a raster holds exactly its own pixels`() {
        val fine = VectorRaster(2, 3, ByteArray(2 * 3 * 4))
        assertEquals(24, fine.pixels.size)
        assertFailsWith<IllegalArgumentException> { VectorRaster(2, 3, ByteArray(10)) }
        assertFailsWith<IllegalArgumentException> { VectorRaster(0, 3, ByteArray(0)) }
    }
}
