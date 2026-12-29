package dev.hivens.browse.page

import dev.hivens.catalogue.api.SearchStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What a pack list with nothing to show says: in the name of the source that answered,
 * in every language the launcher ships, and a case of its own where no source is loaded.
 */
class BrowseNoticeTest {

    private val languages = listOf("en", "ru", "de", "ja")

    /** The words the mirror's name took in each language before the texts named the source. */
    private val mirrorWords = listOf("mirror", "Mirror", "зеркал", "Зеркал", "ミラー")

    private fun notice(status: SearchStatus, language: String) =
        browseNotice(status, "Shelf", browseWords(language))

    @Test
    fun `an empty and an unreachable source are named, in every language`() {
        languages.forEach { language ->
            listOf(SearchStatus.Empty, SearchStatus.Failed()).forEach { status ->
                val said = checkNotNull(notice(status, language))
                val text = said.title + " " + said.message
                assertTrue("Shelf" in text, "$language $status names the source: $text")
                assertFalse(mirrorWords.any { it in text }, "$language $status names no other source: $text")
            }
        }
    }

    /** A search for a pack the mirror does not have said the mirror lists none. */
    @Test
    fun `a search that finds nothing says nothing of the catalogue`() {
        languages.forEach { language ->
            val words = browseWords(language)
            assertEquals(BrowseNotice(words.text("contentEmpty")), browseNotice(SearchStatus.Empty, "Shelf", words, narrowed = true), language)
        }
    }

    @Test
    fun `what a source threw is not said to a person`() {
        assertEquals(notice(SearchStatus.Failed(), "ru"), notice(SearchStatus.Failed("Failed to connect to /127.0.0.1:9"), "ru"))
    }

    @Test
    fun `no source loaded is its own case, and says nothing of a source`() {
        languages.forEach { language ->
            val said = checkNotNull(notice(SearchStatus.NoSource, language))
            assertFalse("Shelf" in said.title + said.message, "nobody was asked, so nobody is named")
            assertNotEquals(notice(SearchStatus.Empty, language)?.title, said.title, "$language tells it from an empty list")
            assertNotEquals(said.title, "browseNoSourceTitle", "$language has the words")
        }
    }

    @Test
    fun `a list that shows something says nothing`() {
        assertNull(notice(SearchStatus.Loaded, "en"))
        assertNull(notice(SearchStatus.Loading, "en"))
    }
}
