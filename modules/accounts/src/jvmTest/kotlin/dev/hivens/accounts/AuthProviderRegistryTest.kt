package dev.hivens.accounts

import dev.hivens.accounts.provider.api.AccountProvider
import dev.hivens.accounts.provider.api.AuthCapabilities
import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.accounts.provider.api.SessionData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AuthProviderRegistryTest {

    private fun fake(providerId: String, licence: Boolean = false) = object : AuthProvider {
        override val id = providerId
        override val licensed = licence
        override val displayName = providerId
        override val capabilities = AuthCapabilities(supports2FA = false)
        override suspend fun login(username: String, password: String) = SessionData()
        override suspend fun completeTwoFactor(
            username: String, password: String, continuation: String, code: String,
        ) = SessionData()
    }

    @Test
    fun `resolves registered providers by id and reports membership`() {
        val sc = fake("smartycraft")
        val offline = fake("offline")
        val registry = AuthProviderRegistry(listOf(sc, offline))

        assertSame(sc, registry["smartycraft"])
        assertSame(offline, registry["offline"])
        assertTrue(registry.contains("offline"))
        assertFalse(registry.contains("microsoft"))
        assertNull(registry["microsoft"])
        assertEquals(2, registry.all.size)
    }

    @Test
    fun `it answers for the providers there are at the moment`() {
        var there = listOf(AccountProvider(fake("a")), AccountProvider(fake("b", licence = true)))
        val registry = AuthProviderRegistry { there }

        assertEquals("b", registry.licensed?.id)
        assertEquals(0, registry.faceOrderOf("b"))

        there = there.take(1)
        assertNull(registry.licensed)
        assertNull(registry.faceOrderOf("b"))
    }

    @Test
    fun `a licence fronts the launcher whatever is offered first, and among equals the one offered first does`() {
        val registry = AuthProviderRegistry(listOf(fake("password"), fake("other"), fake("licence", licence = true), fake("second licence", licence = true)))

        assertEquals(listOf("password", "other", "licence", "second licence"), providersOf(registry).map { it.key }, "the forms stand by rank alone")
        assertEquals(listOf("licence", "second licence", "password", "other"), registry.all.map { it.id }.sortedBy { registry.faceOrderOf(it) })
    }
}
