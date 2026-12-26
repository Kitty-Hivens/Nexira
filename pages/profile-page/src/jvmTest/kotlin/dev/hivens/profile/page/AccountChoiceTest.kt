package dev.hivens.profile.page

import dev.hivens.accounts.api.AccountView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Which account of a provider plays, as the page offers it. */
class AccountChoiceTest {

    private fun account(provider: String, name: String) = AccountView(provider, accountId = name, name = name, uuid = "")

    @Test
    fun `the accounts of one provider are offered by name, with its active one chosen`() {
        val kept = listOf(account("first", "Steve"), account("second", "Zoe"), account("first", "alex"), account("second", "Bob"))
        val choice = assertNotNull(choiceOf(kept, "first"))
        assertEquals(listOf("alex", "Steve"), choice.accounts.map { it.name })
        assertEquals("Steve", choice.chosen.name)
        assertEquals("Zoe", choiceOf(kept, "second")?.chosen?.name)
    }

    @Test
    fun `one account leaves nothing to choose, whatever other providers have`() {
        assertNull(choiceOf(listOf(account("first", "Steve"), account("second", "Alex"), account("second", "Bob")), "first"))
        assertNull(choiceOf(emptyList(), "first"))
    }
}
