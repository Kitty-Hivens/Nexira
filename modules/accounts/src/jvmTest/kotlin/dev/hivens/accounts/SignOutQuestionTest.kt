package dev.hivens.accounts

import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** A window's sign-out question: asked, answered, and closed by itself once nobody is signed in. */
class SignOutQuestionTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = scope.cancel()

    private val session = MutableStateFlow<SessionState>(SessionState.SignedIn(SessionView("Alex", "", "microsoft", offline = false)))
    private var signedOut = 0
    private val question = SignOutQuestion(session, scope) { signedOut++ }

    @Test
    fun `a no closes the question and signs nothing out, a yes closes it and signs out`() {
        question.ask()
        assertTrue(question.asked.value)
        question.answer(false)
        assertFalse(question.asked.value)
        assertEquals(0, signedOut)
        question.ask()
        question.answer(true)
        assertFalse(question.asked.value)
        assertEquals(1, signedOut)
    }

    @Test
    fun `an open question closes itself once nobody is signed in, signing nothing out`() = runBlocking {
        question.ask()
        assertTrue(question.asked.value)
        session.value = SessionState.SignedOut
        withTimeout(5.seconds) { question.asked.first { !it } }
        assertEquals(0, signedOut)
    }
}
