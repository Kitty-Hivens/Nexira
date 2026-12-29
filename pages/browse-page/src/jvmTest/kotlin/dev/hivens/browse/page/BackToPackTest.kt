package dev.hivens.browse.page

import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.history.api.History
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pages.api.ScreenId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BackToPackTest {
    private val home = History(ScreenId("home"))

    /** The arrow showed the pack anew, so back from it led through the catalogue again. */
    @Test
    fun `the way back to the pack is the entry it was left at, and nothing new is opened`() {
        val browsing = home.show(PackPage.show("create")).show(BrowsePage.into("create"))
        val behind = assertNotNull(browsing.behind(PackPage.show("create")))
        assertEquals(home.show(PackPage.show("create")).entries, browsing.backTo(behind).entries)
    }

    @Test
    fun `a pack that is not behind has no entry to go back to`() {
        val browsing = home.show(PackPage.show("other")).show(BrowsePage.into("create"))
        assertNull(browsing.behind(PackPage.show("create")))
    }
}
