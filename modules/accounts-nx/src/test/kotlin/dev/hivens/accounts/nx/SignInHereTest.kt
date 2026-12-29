package dev.hivens.accounts.nx

import dev.hivens.accounts.api.SignInError
import dev.hivens.accounts.api.SignInFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the card does with a sign-in asked in it, open or closed over it. */
class SignInHereTest {

    private val here = SignInHere()
    private val working = mapOf("sc" to SignInFlow.Working)
    private val code = mapOf("sc" to SignInFlow.SecondFactor())
    private val refused = mapOf("sc" to SignInFlow.Failed(SignInError(SignInError.REJECTED)))

    @Test
    fun `one that worked closes its form, whatever it changed of the accounts`() {
        here.picked = "sc"
        here.follow(working, open = true)
        here.follow(emptyMap(), open = true)
        assertNull(here.picked)
    }

    @Test
    fun `a code asked for while the card is closed opens it, once`() {
        here.follow(working, open = true)
        assertFalse(here.follow(working, open = false))
        assertTrue(here.follow(code, open = false))
        assertFalse(here.follow(code, open = true))
        assertFalse(here.follow(code, open = false), "closed over the question by the person, it stays closed")
        assertEquals("sc", here.picked)
    }

    @Test
    fun `a refusal opens the card on its form, and typing over it leaves the form open`() {
        here.follow(working, open = true)
        assertTrue(here.follow(refused, open = false))
        assertEquals("sc", here.picked)
        here.follow(emptyMap(), open = true)
        assertEquals("sc", here.picked)
    }

    @Test
    fun `one given up leaves the form as it was`() {
        here.follow(code, open = true)
        here.giveUp()
        here.follow(emptyMap(), open = true)
        assertEquals("sc", here.picked)
    }

    @Test
    fun `a sign-in made elsewhere opens nothing, and is gone on with in a card opened over it`() {
        assertFalse(here.follow(code, open = false))
        assertNull(here.picked)
        here.follow(code, open = true)
        assertEquals("sc", here.picked)
    }
}
