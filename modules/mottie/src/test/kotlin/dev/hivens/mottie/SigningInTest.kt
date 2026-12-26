package dev.hivens.mottie

import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.accounts.api.SignInError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SigningInTest {
    private val smartyCraft = ProviderView("smartycraft", "SmartyCraft", ProviderView.PASSWORD)
    private val microsoft = ProviderView("microsoft", "Microsoft", ProviderView.DEVICE_CODE)
    private val offline = ProviderView(AccountKeys.OFFLINE, "Offline", ProviderView.OFFLINE)

    @Test
    fun `a way in is drawn where the build has it, and one nobody here knows is not`() {
        assertEquals(listOf(smartyCraft, microsoft), ways(listOf(smartyCraft, microsoft, offline, ProviderView("x", "X", "smoke-signals"))))
        assertEquals(listOf(smartyCraft), ways(listOf(smartyCraft, offline)))
    }

    @Test
    fun `every failure has words of its own`() {
        val codes = with(SignInError) {
            listOf(
                EMPTY, UNKNOWN_LOGIN, WRONG_PASSWORD, NOT_ACTIVATED, WRONG_CODE, SECOND_FACTOR_EXPIRED, SECOND_FACTOR_UNSUPPORTED, DECLINED,
                DEVICE_CODE_EXPIRED, NO_GAME, NO_PROFILE, REGION, CHILD_ACCOUNT, UNREACHABLE, UNAVAILABLE, REJECTED, FAILED,
            )
        }
        for (code in codes) assertFalse("error." in SignInError(code).line("SmartyCraft"), code)
        assertEquals("SmartyCraft отказал во входе: Virtual account", SignInError(SignInError.REJECTED, "Virtual account").line("SmartyCraft"))
        assertEquals("Неверный пароль", SignInError(SignInError.WRONG_PASSWORD, "Invalid password").line("SmartyCraft"))
        assertEquals(Words["error.failed"], SignInError("a-code-from-tomorrow").line("Microsoft"))
    }

    private fun account(provider: String, name: String) = AccountView(provider, "id-$name", name, "id-$name")
    private val steve = SessionView("Steve", "id-Steve", "smartycraft", offline = false)

    @Test
    fun `two accounts of one provider are two, and leaving one is not leaving all`() {
        val kept = listOf(account("smartycraft", "Steve"), account("smartycraft", "Alex"))
        assertFalse(isLast(steve, kept))
        assertEquals("Steve", Players(SessionState.SignedIn(steve), kept, emptyMap()).playing?.name)
        assertTrue(isLast(steve, kept.take(1)))
        // Signed in and not kept: there is no account to remove, only a session to end.
        assertTrue(isLast(steve, emptyList()))
    }

    @Test
    fun `an account whose provider is not in the build can be let go of, the active one of its provider at a time`() {
        val kept = listOf(account("elsewhere", "Zed"), account("smartycraft", "Steve"), account("elsewhere", "Ann"))
        val players = Players(null, kept, emptyMap())
        assertEquals(listOf("Zed"), players.accounts.filter { players.leftBehind(it, listOf(smartyCraft)) }.map { it.name })
        assertEquals(emptyList(), players.accounts.filter { players.leftBehind(it, null) }, "nothing is known of the providers yet")
        for (word in listOf("account.absent", "forget.title", "forget.yes", "forget.line")) assertFalse(Words[word] == word, word)
    }

    @Test
    fun `the accounts stand where they stood whichever of them is active`() {
        val kept = listOf(account("smartycraft", "Steve"), account("smartycraft", "Alex"))
        fun order(all: List<AccountView>) = Players(null, all, emptyMap()).accounts.map { it.name }
        assertEquals(order(kept), order(kept.reversed()))
    }

    @Test
    fun `a count is short and a word of the catalogue reads as one`() {
        assertEquals(listOf("950", "1,0K", "12,3K", "4,1M"), listOf(950L, 1_000L, 12_345L, 4_123_456L).map(::short))
        assertEquals("Game mechanics", readable("game-mechanics"))
        assertEquals("Hivens", nameOf("Mirror"))
        assertEquals("somebody-else", nameOf("somebody-else"))
    }

    @Test
    fun `versions are by their line`() =
        assertEquals(listOf("26.4" to listOf("26.4"), "1.21" to listOf("1.21.1", "1.21")), linesOf(listOf("26.4", "1.21.1", "1.21")))
}
