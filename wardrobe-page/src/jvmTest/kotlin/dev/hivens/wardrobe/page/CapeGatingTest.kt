package dev.hivens.wardrobe.page

import dev.hivens.accounts.api.Permitted
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CapeGatingTest {

    @Test fun `no account hides the cape block`() {
        assertFalse(capeSectionVisible(hasScAccount = false, cape = Permitted.Unknown))
        assertFalse(capeSectionVisible(hasScAccount = false, cape = Permitted.Yes))
    }

    @Test fun `an account whose service says no hides it`() {
        assertFalse(capeSectionVisible(hasScAccount = true, cape = Permitted.No))
    }

    @Test fun `an account whose service says yes sees it`() {
        assertTrue(capeSectionVisible(hasScAccount = true, cape = Permitted.Yes))
    }

    @Test fun `an unknown answer fails open`() {
        // The service unreachable, its page unreadable, or a session that has not resolved yet: the
        // block stays visible with its hint rather than silently locking out somebody entitled to it.
        assertTrue(capeSectionVisible(hasScAccount = true, cape = Permitted.Unknown))
    }
}
