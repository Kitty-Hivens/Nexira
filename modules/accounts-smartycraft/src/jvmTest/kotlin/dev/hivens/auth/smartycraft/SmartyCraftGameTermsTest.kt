package dev.hivens.auth.smartycraft

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SmartyCraftGameTermsTest {

    private val config = BridgeConfig(baseUrl = "https://bridge.example")

    /** authlib ignores every host where one it knows is missing, and takes the token to Mojang. */
    @Test
    fun `every address authlib has read since 1-16-4 leads to the bridge`() {
        val args = SmartyCraftGameTerms(config).terms().jvmArgs.associate { it.removePrefix("-D").substringBefore('=') to it.substringAfter('=') }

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
    fun `every game that joins is started with the agent, which is told the bridge`() {
        val agent = SmartyCraftGameTerms(config).terms().agents.single()
        assertEquals(
            "join=https://bridge.example/launcher/auth_joinserver.php,hasJoined=https://bridge.example/launcher/auth_has_joined.php," +
                "profile=https://bridge.example/launcher/auth_profile.php?user=," +
                "skinHost=www.smartycraft.ru,skinDomain=smartycraft.ru,skinDomain=bridge.example,unsignedTextures=true,joinAnswersBody=true",
            agent.options,
        )
        assertNotNull(agent.open(), "the module carries its agent").close()
    }
}
