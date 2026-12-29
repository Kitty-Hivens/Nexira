package dev.hivens.authlib.agent

import dev.hivens.authlib.redirect.AuthlibRedirect
import java.util.jar.JarInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What a provider writes, read by the agent it is written for. In the agent's package, where its parser is. */
class AuthlibRedirectTest {

    private fun AuthlibRedirect.read(): AuthlibRedirectAgent.Redirect = AuthlibRedirectAgent.parse(agent().options)

    private fun AuthlibRedirectAgent.Redirect.texts(): Map<String, String> = replacements.mapValues { it.value.decodeToString() }

    @Test
    fun `every value comes to the agent as it was given, whatever is in it`() {
        val read = AuthlibRedirect(
            join = "https://sessions.example:8443/join?a=b&c=d,e",
            hasJoined = "https://sessions.example/100%/has joined+\u00e9",
            profile = "https://sessions.example/profile?user=",
            skinHost = "skins.example",
            skinDomains = listOf("example", ".cdn.example"),
            unsignedTextures = true,
            joinAnswersBody = true,
        ).read()

        assertEquals(
            mapOf(
                "https://sessionserver.mojang.com/session/minecraft/join" to "https://sessions.example:8443/join?a=b&c=d,e",
                "https://sessionserver.mojang.com/session/minecraft/hasJoined" to "https://sessions.example/100%/has joined+\u00e9",
                "https://sessionserver.mojang.com/session/minecraft/profile/" to "https://sessions.example/profile?user=",
                "textures.minecraft.net" to "skins.example",
                ".minecraft.net" to ".example",
                ".mojang.com" to ".cdn.example",
            ),
            read.texts(),
        )
        assertTrue(read.unsignedTextures && read.joinAnswersBody)
    }

    @Test
    fun `what a provider leaves out stays as authlib ships it`() {
        val read = AuthlibRedirect(join = "https://sessions.example/join").read()
        assertEquals(setOf("https://sessionserver.mojang.com/session/minecraft/join"), read.texts().keys)
        assertFalse(read.unsignedTextures || read.joinAnswersBody)
        assertTrue(AuthlibRedirect().read().isEmpty)
    }

    @Test
    fun `the options are one word of a command line`() {
        val options = AuthlibRedirect(join = "https://sessions.example/a b\"c", skinHost = "skins.example").agent().options
        assertTrue(options.all { it in '!'..'~' && it != '"' }, options)
    }

    @Test
    fun `a third skin domain is refused where it is written`() {
        assertFailsWith<IllegalArgumentException> { AuthlibRedirect(skinDomains = listOf("a.example", "b.example", "c.example")) }
    }

    @Test
    fun `the jar comes with it and is the agent`() {
        val jar = assertNotNull(AuthlibRedirect().agent().open(), "the build put the agent among the resources")
        val manifest = JarInputStream(jar).use { it.manifest }
        assertEquals(AuthlibRedirectAgent::class.java.name, manifest.mainAttributes.getValue("Premain-Class"))
    }
}
