package dev.hivens.packs

import dev.hivens.packs.api.PackArt
import dev.hivens.packs.sources.PackArtResolver
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.packs.sources.SourceWorks
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PackCoversTest {

    private val shelf = PackOrigin("Shelf")

    private fun pack(id: String, icon: String? = null) =
        PackInstance(id = id, packRef = PackReference(shelf, id), displayName = id, instanceDirName = id, createdAtEpoch = 0, iconUrl = icon)

    @Test
    fun `the captured picture stands until the source answers, and a pack added later is asked about too`() = runTest {
        val packs = MutableStateFlow(listOf(pack("a", icon = "old")))
        val work = object : SourcePackWork {
            override suspend fun art(packId: String) = PackArt("new-$packId", null)
        }
        val covers = PackCovers(packs, PackArtResolver(SourceWorks.of(shelf to work)), backgroundScope)
        assertEquals("old", covers.of(packs.value.single()).iconUrl)
        runCurrent()
        assertEquals("new-a", covers.of(packs.value.single()).iconUrl)

        packs.value += pack("b")
        runCurrent()
        assertEquals(setOf("a", "b"), covers.resolved.value.keys)
        assertEquals("new-b", covers.of(packs.value.last()).iconUrl)
    }

    @Test
    fun `a source that did not answer is asked again later, and one that did is not`() = runTest {
        var asked = 0
        val work = object : SourcePackWork {
            override suspend fun art(packId: String): PackArt = if (++asked == 1) throw IOException("offline") else PackArt("new", null)
        }
        val packs = MutableStateFlow(listOf(pack("a")))
        val covers = PackCovers(packs, PackArtResolver(SourceWorks.of(shelf to work)), backgroundScope, retryAfter = 5.minutes)
        runCurrent()
        assertEquals(PackArt.NONE, covers.of(packs.value.single()))
        advanceTimeBy(6.minutes)
        assertEquals("new", covers.of(packs.value.single()).iconUrl)
        advanceTimeBy(60.minutes)
        assertEquals(2, asked)
    }

    @Test
    fun `a source that never answers is let go of, until it is asked about again`() = runTest {
        var asked = 0
        val work = object : SourcePackWork {
            override suspend fun art(packId: String): PackArt {
                asked++
                throw IOException("404")
            }
        }
        val covers = PackCovers(MutableStateFlow(listOf(pack("a"))), PackArtResolver(SourceWorks.of(shelf to work)), backgroundScope, retryAfter = 5.minutes)
        advanceTimeBy(1.days)
        assertEquals(5, asked)
        covers.askAgain()
        runCurrent()
        assertEquals(6, asked)
    }
}
