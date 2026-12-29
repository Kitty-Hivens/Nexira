package dev.hivens.accounts.nx

import dev.hivens.accounts.api.SignInError
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.take
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A refused sign-in reads in the person's language, whatever language the provider answered in. */
class SignInErrorTextTest {

    private val languages = listOf("en", "ru", "de", "ja")

    private fun stringsIn(language: String): Strings =
        I18nEngine(null, language).apply { take(AccountsNxModule.ID, AccountsNxModule.strings) }.current.value.strings(AccountsNxModule.ID)

    @Test
    fun `every reason a person can act on has words of its own in every shipped language`() {
        val codes = with(SignInError) {
            listOf(
                EMPTY, UNKNOWN_LOGIN, WRONG_PASSWORD, NOT_ACTIVATED, WRONG_CODE, SECOND_FACTOR_EXPIRED, SECOND_FACTOR_UNSUPPORTED,
                DECLINED, DEVICE_CODE_EXPIRED, NO_GAME, NO_PROFILE, REGION, CHILD_ACCOUNT, UNREACHABLE,
            )
        }
        for (language in languages) {
            val s = stringsIn(language)
            val said = codes.map { SignInError(it, "Invalid password").words(s) }
            assertEquals(codes.size, said.toSet().size, "$language: $said")
            assertTrue("https://service.example" in SignInError(SignInError.NO_PROFILE, page = "https://service.example").words(s), "$language: the page is named where there is one")
            assertTrue(said.none { "Invalid password" in it || it.startsWith("loginError") || it.startsWith("auth2fa") }, "$language: $said")
        }
    }

    @Test
    fun `a refusal with no word of its own stands beside what the provider said of it`() {
        for (language in languages) {
            val s = stringsIn(language)
            assertEquals("${s.text("loginErrorGeneric")}: Virtual account", SignInError(SignInError.REJECTED, "Virtual account").words(s))
            assertEquals(s.text("loginErrorGeneric"), SignInError("a-code-from-tomorrow").words(s))
        }
    }

    @Test
    fun `a code that came too late for a launch asks for the next one and not for a sign-in`() {
        for (language in languages) {
            val s = stringsIn(language)
            val late = SignInError(SignInError.SECOND_FACTOR_EXPIRED)
            assertFalse(late.words(s) == late.askedAgain(s), language)
            assertEquals(s.text("auth2faInvalid"), SignInError(SignInError.WRONG_CODE).askedAgain(s))
        }
    }
}
