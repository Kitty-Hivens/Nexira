package dev.hivens.packs.sources

import dev.hivens.catalogue.api.CatalogueCard
import dev.hivens.catalogue.api.PackDetails
import dev.hivens.catalogue.api.PackListing
import dev.hivens.catalogue.api.PackSources
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.SourcePackWork
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

/** How a pack's source is found through what the catalogue lists. */
class CatalogueSourceWorksTest {

    private open class Listing(private val origin: String) : PackListing {
        override suspend fun search(query: String, page: Int): List<CatalogueCard> = emptyList()
        override suspend fun details(packId: String): PackDetails = PackDetails(origin, packId, packId, "")
        override suspend fun versions(packId: String): List<ProjectBuild> = emptyList()
    }

    /** A listing whose module brought what the source does to its packs. */
    private class Working : Listing(KIT), SourcePackWork

    private val working = Working()
    private val listed = mutableMapOf(KIT to working, PLAIN to Listing(PLAIN))
    private val catalogue = object : PackSources {
        override fun listing(id: String): PackListing? = listed[id]
    }

    @Test
    fun `a source answers with the work its listing does, and one that brings none only lists`() {
        val works = SourceWorks.listedBy { catalogue }

        assertSame(working, assertIs<SourceStatus.Loaded>(works.status(PackOrigin(KIT))).work)
        assertSame(SourceWorks.ListingOnly, assertIs<SourceStatus.Loaded>(works.status(PackOrigin(PLAIN))).work)
        assertEquals(SourceStatus.Missing(PackOrigin("Gone")), works.status(PackOrigin("Gone")))
        assertEquals(SourceStatus.None, works.status(PackOrigin.Local), "a pack of the player's own has no source to ask")
    }

    @Test
    fun `a source brought in or taken away is what the next question reads`() {
        val works = SourceWorks.listedBy { catalogue }
        listed -= KIT
        assertEquals(SourceStatus.Missing(PackOrigin(KIT)), works.status(PackOrigin(KIT)))
        listed[KIT] = working
        assertSame(working, works.work(PackOrigin(KIT)))
    }

    @Test
    fun `with no catalogue brought in every source is missing, and one brought in later is asked`() {
        var brought: PackSources? = null
        val works = SourceWorks.listedBy { brought }
        assertEquals(SourceStatus.Missing(PackOrigin(KIT)), works.status(PackOrigin(KIT)))
        brought = catalogue
        assertSame(working, works.work(PackOrigin(KIT)))
    }

    private companion object {
        const val KIT = "Kit"
        const val PLAIN = "Plain"
    }
}
