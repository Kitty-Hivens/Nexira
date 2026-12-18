package dev.hivens.wardrobe.page

import dev.hivens.wardrobe.api.CapeStanding
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CapeGatingTest {

    @Test fun `no account hides the cape block`() {
        assertFalse(capeSectionVisible(hasAccount = false, cape = CapeStanding.Unknown))
        assertFalse(capeSectionVisible(hasAccount = false, cape = CapeStanding.Allowed))
    }

    @Test fun `an account whose service says no hides it`() {
        assertFalse(capeSectionVisible(hasAccount = true, cape = CapeStanding.Refused))
    }

    @Test fun `an account that may not set a cape and still wears one sees it`() {
        assertTrue(capeSectionVisible(hasAccount = true, cape = CapeStanding.Refused, wearing = true))
    }

    @Test fun `an account whose service says yes sees it`() {
        assertTrue(capeSectionVisible(hasAccount = true, cape = CapeStanding.Allowed))
    }

    @Test fun `an unknown answer fails open`() {
        // The service unreachable, its page unreadable, or a session that has not resolved yet: the
        // block stays visible with its hint rather than silently locking out somebody entitled to it.
        assertTrue(capeSectionVisible(hasAccount = true, cape = CapeStanding.Unknown))
    }

    @Test
    fun `capes the service gives are there to choose between, and where it gave none there is nothing`() {
        assertTrue(capeSectionVisible(hasAccount = true, cape = CapeStanding.Given, given = 2))
        assertFalse(capeSectionVisible(hasAccount = true, cape = CapeStanding.Given, given = 0))
    }
}
