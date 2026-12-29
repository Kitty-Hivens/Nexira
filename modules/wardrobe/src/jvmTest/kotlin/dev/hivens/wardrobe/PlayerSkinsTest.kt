package dev.hivens.wardrobe

import dev.hivens.clock.Clock
import dev.hivens.http.HttpClientProvider
import dev.hivens.wardrobe.api.PlayerRef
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
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

@Tag("integration")
class PlayerSkinsTest {
    private val folder: Path = Files.createTempDirectory("player-skins")
    private val noNetwork = HttpClientProvider { error("the network is not to be asked") }

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() = folder.deleteRecursively()

    @Test
    fun `a skin kept lately is answered without the network`() = runBlocking {
        val skins = PlayerSkins(noNetwork, folder, textureOf = { _, _ -> error("nor is the account's service") })
        val kept = png(0xFF202020.toInt())
        skins.file(PlayerRef("steve", "third")).writeBytes(kept)
        assertContentEquals(kept, skins.find(PlayerRef("steve", "third")))
        assertEquals(PlayerSkinView.Status.Found, skins.views.value.getValue("third:steve").status)
        assertEquals(skins.file(PlayerRef("steve", "third")).toString(), skins.views.value.getValue("third:steve").texture)
    }

    @Test
    fun `a kept skin is stale half an hour on`() {
        var now = 0L
        val skins = PlayerSkins(noNetwork, folder, textureOf = { _, _ -> null }, clock = Clock { now })
        val file = skins.file(PlayerRef("steve", "third")).also { it.writeBytes(png(0)) }
        now = file.getLastModifiedTime().toMillis()
        assertFalse(skins.stale(file))
        now += 31 * 60 * 1000L
        assertTrue(skins.stale(file))
    }

    @Test
    fun `a player whose skin cannot be fetched has none`() = runBlocking {
        val skins = PlayerSkins(HttpClientProvider { error("no network") }, folder, textureOf = { _, _ -> "https://skins.example/nobody.png" })
        assertNull(skins.find(PlayerRef("nobody", "third")))
        assertEquals(PlayerSkinView.Status.None, skins.views.value.getValue("third:nobody").status)
    }

    @Test
    fun `an old skin stands in where the network is not there`() = runBlocking {
        var now = 0L
        val skins = PlayerSkins(HttpClientProvider { error("no network") }, folder, textureOf = { _, _ -> "https://skins.example/steve.png" }, clock = Clock { now })
        val kept = png(0xFF202020.toInt())
        now = skins.file(PlayerRef("steve", "third")).also { it.writeBytes(kept) }.getLastModifiedTime().toMillis() + 60 * 60 * 1000L
        assertContentEquals(kept, skins.find(PlayerRef("steve", "third")))
    }

    @Test
    fun `two players of one name at two services are two`() {
        val skins = PlayerSkins(noNetwork, folder, textureOf = { _, _ -> null })
        assertNotEquals(skins.file(PlayerRef("Steve", "third")), skins.file(PlayerRef("Steve", "microsoft", "aaaa")))
    }

    @Test
    fun `a kept file that is no picture is not answered`() = runBlocking {
        val skins = PlayerSkins(noNetwork, folder, textureOf = { _, _ -> null })
        skins.file(PlayerRef("steve", "third")).writeBytes(byteArrayOf(1, 2, 3))
        assertNull(skins.find(PlayerRef("steve", "third")))
    }

    @Test
    fun `asked again the kept one is let go`() = runBlocking {
        val skins = PlayerSkins(noNetwork, folder, textureOf = { _, _ -> null })
        skins.file(PlayerRef("steve", "third")).writeBytes(png(0))
        assertNull(skins.find(PlayerRef("steve", "third"), again = true))
        assertFalse(skins.file(PlayerRef("steve", "third")).exists())
    }

    @Test
    fun `asked again the account's service is asked again too`() = runBlocking {
        val asked = mutableListOf<Boolean>()
        val skins = PlayerSkins(noNetwork, folder, textureOf = { _, again -> asked += again; null })
        skins.find(PlayerRef("steve", "third"))
        skins.find(PlayerRef("steve", "third"), again = true)
        assertEquals(listOf(false, true), asked)
    }

    @Test
    fun `no name leads out of the folder`() {
        val skins = PlayerSkins(noNetwork, folder.resolve("in").createDirectories(), textureOf = { _, _ -> null })
        listOf("../../x", "a/b", "..\\c", "x".repeat(500)).forEach { name -> assertEquals(folder.resolve("in"), skins.file(PlayerRef(name, "third")).normalize().parent) }
    }
}
