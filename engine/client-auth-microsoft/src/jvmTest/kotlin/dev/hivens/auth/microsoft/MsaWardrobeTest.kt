package dev.hivens.auth.microsoft

import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.accounts.api.AccountName
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.http.HttpClientProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import java.io.File
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MsaWardrobeTest {
    private val account = AccountName("microsoft", "Gamer", "aaaa")
    private val session = SessionData(playerName = "Gamer", uuid = "aaaa", accessToken = "TOKEN")
    private val asked = mutableListOf<String>()

    private fun wardrobe(signedIn: Boolean = true, answer: (String) -> Pair<HttpStatusCode, String>) = MsaWardrobe(
        HttpClientProvider {
            HttpClient(MockEngine { request ->
                asked += "${request.method.value} ${request.url.host}${request.url.encodedPath} ${request.headers["Authorization"].orEmpty()} ${request.body.toByteArray().decodeToString(throwOnInvalidSequence = false)}"
                answer(request.url.host).let { (status, body) -> respond(body, status) }
            })
        },
        sessionOf = { session.takeIf { signedIn } },
    )

    private fun worn(textures: String) = """{"properties":[{"name":"textures","value":"${Base64.getEncoder().encodeToString("""{"textures":{$textures}}""".toByteArray())}"}]}"""

    @Test
    fun `an account is told its skin and the capes it owns`() = runTest {
        val look = wardrobe {
            HttpStatusCode.OK to """{"skins":[{"id":"1","state":"ACTIVE","url":"http://textures.minecraft.net/texture/s"}],
                "capes":[{"id":"c1","state":"INACTIVE","url":"http://textures.minecraft.net/texture/a","alias":"Migrator"},{"id":"c2","state":"ACTIVE","url":"http://textures.minecraft.net/texture/b","alias":"Vanilla"}]}"""
        }.of(account)
        assertEquals("https://textures.minecraft.net/texture/s", look.skinUrl)
        assertEquals(listOf("Migrator" to false, "Vanilla" to true), look.capes?.map { it.name to it.worn })
    }

    @Test
    fun `a token that ran out still leaves what everybody is told`() = runTest {
        val look = wardrobe { host ->
            if (host == "api.minecraftservices.com") HttpStatusCode.Unauthorized to "" else HttpStatusCode.OK to worn(""""SKIN":{"url":"http://textures.minecraft.net/texture/p"}""")
        }.of(account)
        assertEquals("https://textures.minecraft.net/texture/p", look.skinUrl)
    }

    @Test
    fun `an account with no skin is known to be bare, and one nobody answered for is not`() = runTest {
        assertTrue(wardrobe(signedIn = false) { HttpStatusCode.OK to worn("") }.of(account).bare)
        val unknown = wardrobe(signedIn = false) { HttpStatusCode.InternalServerError to "" }.of(account)
        assertNull(unknown.skinUrl)
        assertTrue(!unknown.bare)
    }

    @Test
    fun `a skin goes with its arms, and a cape is chosen or taken off`() = runTest {
        val png = File.createTempFile("skin", ".png").apply { deleteOnExit(); writeText("THE PICTURE") }
        val wardrobe = wardrobe { HttpStatusCode.OK to "{}" }
        assertEquals(SkinUploadStatus.Done, wardrobe.upload(png.path, cape = false, slim = true, session))
        assertTrue(listOf("slim", "THE PICTURE", "Bearer TOKEN").all { it in asked.last() }, asked.last())
        assertEquals(SkinUploadStatus.Done, wardrobe.upload(png.path, cape = false, slim = false, session))
        assertTrue("classic" in asked.last(), asked.last())
        assertEquals(SkinUploadStatus.Done, wardrobe.chooseCape("c1", session))
        assertTrue(asked.last().startsWith(HttpMethod.Put.value) && """{"capeId":"c1"}""" in asked.last(), asked.last())
        assertEquals(SkinUploadStatus.Done, wardrobe.chooseCape(null, session))
        assertTrue(asked.last().startsWith(HttpMethod.Delete.value))
    }

    @Test
    fun `a picture the service does not take is refused in its own words`() = runTest {
        val png = File.createTempFile("skin", ".png").apply { deleteOnExit() }
        val refused = wardrobe { HttpStatusCode.BadRequest to """{"errorMessage":"Could not validate image"}""" }.upload(png.path, cape = false, slim = false, session)
        assertEquals(SkinUploadStatus.Failed(detail = "Could not validate image"), refused)
    }
}
