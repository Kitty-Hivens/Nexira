package dev.hivens.mottie

import dev.hivens.accounts.AccountTrouble
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionView
import dev.hivens.accounts.api.SignInError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SigningInTest {
    private val smartyCraft = ProviderView(AccountKeys.SMARTYCRAFT, "SmartyCraft", ProviderView.PASSWORD)
    private val microsoft = ProviderView(AccountKeys.MICROSOFT, "Microsoft", ProviderView.DEVICE_CODE)
    private val offline = ProviderView(AccountKeys.OFFLINE, "Offline", ProviderView.OFFLINE)

    @Test
    fun `a way in is drawn where the build has it, and one nobody here knows is not`() {
        assertEquals(listOf(smartyCraft, microsoft), ways(listOf(smartyCraft, microsoft, offline, ProviderView("x", "X", "smoke-signals"))))
        assertEquals(listOf(smartyCraft), ways(listOf(smartyCraft, offline)))
    }

    @Test
    fun `every failure has words of its own`() {
        val codes = with(SignInError) { listOf(EMPTY, WRONG_CODE, SECOND_FACTOR_EXPIRED, SECOND_FACTOR_UNSUPPORTED, UNAVAILABLE, REJECTED, FAILED) }
        for (code in codes) assertFalse("error." in SignInError(code).line("SmartyCraft"), code)
        for (trouble in AccountTrouble.entries) assertFalse(Words["trouble.$trouble"].startsWith("trouble."), trouble.name)
        assertEquals("SmartyCraft не пускает: Invalid password", SignInError(SignInError.REJECTED, "Invalid password").line("SmartyCraft"))
        assertEquals(Words["error.failed"], SignInError("a-code-from-tomorrow").line("Microsoft"))
    }

    @Test
    fun `the last account is left with everything, and another one alone`() {
        fun account(provider: String) = AccountView(provider, "1", "Steve", "")
        val session = SessionView("Steve", "", AccountKeys.SMARTYCRAFT, offline = false)
        assertTrue(isLast(session, listOf(account(AccountKeys.SMARTYCRAFT))))
        // Signed in and not kept: there is no account to remove, only a session to end.
        assertTrue(isLast(session, emptyList()))
        assertFalse(isLast(session, listOf(account(AccountKeys.SMARTYCRAFT), account(AccountKeys.MICROSOFT))))
    }
}
