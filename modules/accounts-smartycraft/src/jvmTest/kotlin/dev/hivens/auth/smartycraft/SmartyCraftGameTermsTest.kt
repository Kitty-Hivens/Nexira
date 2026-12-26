package dev.hivens.auth.smartycraft

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SmartyCraftGameTermsTest {

    private val config = BridgeConfig(baseUrl = "https://bridge.example")

    /** authlib ignores every host where one it knows is missing, and takes the token to Mojang. */
    @Test
    fun `every address authlib has read since 1-16-4 leads to the bridge`() {
        val args = SmartyCraftGameTerms(config) { true }.terms().jvmArgs.associate { it.removePrefix("-D").substringBefore('=') to it.substringAfter('=') }

        assertEquals(
            mapOf(
                "minecraft.api.auth.host" to "https://bridge.example/launcher/",
                "minecraft.api.account.host" to "https://bridge.example/launcher/",
                "minecraft.api.session.host" to "https://bridge.example",
                "minecraft.api.services.host" to "https://bridge.example",
                "minecraft.api.profiles.host" to "https://bridge.example",
                "minecraft.api.discovery.host" to "https://bridge.example/minecraft/client",
            ),
            args,
        )
    }

    @Test
    fun `the agent is told the bridge, and one switched off is told of`() {
        var on = true
        val terms = SmartyCraftGameTerms(config) { on }

        val agent = terms.terms().agents.single()
        assertEquals("host=bridge.example", agent.options)
        assertNotNull(agent.open(), "the module carries its agent").close()
        assertFalse(terms.terms().joinRefused)

        on = false
        assertTrue(terms.terms().agents.isEmpty(), "asked at each launch")
        assertTrue(terms.terms().joinRefused)
    }
}
