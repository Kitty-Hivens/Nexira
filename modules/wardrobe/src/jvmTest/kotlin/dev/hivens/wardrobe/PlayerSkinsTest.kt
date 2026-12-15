package dev.hivens.wardrobe

import dev.hivens.clock.Clock
import dev.hivens.http.HttpClientProvider
import dev.hivens.wardrobe.api.PlayerSkinView
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerSkinsTest {
    private val folder: Path = Files.createTempDirectory("player-skins")
    private val noNetwork = HttpClientProvider { error("the network is not to be asked") }

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() = folder.deleteRecursively()

    @Test
    fun `a skin kept lately is answered without the network`() = runBlocking {
        val skins = PlayerSkins(noNetwork, folder, textureOf = { error("nor is the account's service") })
        val kept = png(0xFF202020.toInt())
        skins.file("steve").writeBytes(kept)
        assertContentEquals(kept, skins.find("steve"))
        assertEquals(PlayerSkinView.Status.Found, skins.views.value.getValue("steve").status)
        assertEquals(skins.file("steve").toString(), skins.views.value.getValue("steve").texture)
    }

    @Test
    fun `a kept skin is stale half an hour on`() {
        var now = 0L
        val skins = PlayerSkins(noNetwork, folder, textureOf = { null }, clock = Clock { now })
        val file = skins.file("steve").also { it.writeBytes(png(0)) }
        now = file.getLastModifiedTime().toMillis()
        assertFalse(skins.stale(file))
        now += 31 * 60 * 1000L
        assertTrue(skins.stale(file))
    }

    @Test
    fun `a player whose skin cannot be fetched has none`() = runBlocking {
        val skins = PlayerSkins(HttpClientProvider { error("no network") }, folder, textureOf = { "https://skins.example/nobody.png" })
        assertNull(skins.find("nobody"))
        assertEquals(PlayerSkinView.Status.None, skins.views.value.getValue("nobody").status)
    }

    @Test
    fun `a kept file that is no picture is not answered`() = runBlocking {
        val skins = PlayerSkins(noNetwork, folder, textureOf = { null })
        skins.file("steve").writeBytes(byteArrayOf(1, 2, 3))
        assertNull(skins.find("steve"))
    }

    @Test
    fun `asked again the kept one is let go`() = runBlocking {
        val skins = PlayerSkins(noNetwork, folder, textureOf = { null })
        skins.file("steve").writeBytes(png(0))
        assertNull(skins.find("steve", again = true))
        assertFalse(skins.file("steve").exists())
    }

    @Test
    fun `no name leads out of the folder`() {
        val skins = PlayerSkins(noNetwork, folder.resolve("in").createDirectories(), textureOf = { null })
        listOf("../../x", "a/b", "..\\c", "x".repeat(500)).forEach { name -> assertEquals(folder.resolve("in"), skins.file(name).normalize().parent) }
    }
}
