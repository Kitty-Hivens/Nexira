package dev.hivens.wardrobe

import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.CapeChoice
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.accounts.api.SkinUpload
import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.accounts.api.SkinUploadView
import dev.hivens.auth.AccountAppearance
import dev.hivens.auth.AccountAppearances
import dev.hivens.auth.AccountName
import dev.hivens.auth.OwnedCape
import dev.hivens.auth.Permitted
import dev.hivens.http.HttpClientProvider
import dev.hivens.wardrobe.api.AddLook
import dev.hivens.wardrobe.api.AddedView
import dev.hivens.wardrobe.api.CapeStanding
import dev.hivens.wardrobe.api.LookKind
import dev.hivens.wardrobe.api.PlayerRef
import dev.hivens.wardrobe.api.RenameLook
import dev.hivens.wardrobe.api.WardrobeView
import dev.hivens.wardrobe.api.WearLook
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

@Tag("integration")
class WardrobeTest {
    private val root: Path = Files.createTempDirectory("wardrobe")
    private val cache = root.resolve("cache").createDirectories()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val players = PlayerSkins(HttpClientProvider { error("no network") }, cache, textureOf = { _, _ -> null })
    private val steve = root.resolve("steve.png").also { it.writeBytes(png(RED)) }
    private val session = MutableStateFlow<SessionState>(SessionState.Resolving)
    private val chosen = mutableListOf<CapeChoice>()
    private val uploads = MutableStateFlow<Map<String, SkinUploadView>>(emptyMap())
    private val sent = mutableListOf<SkinUpload>()
    private var answer: SkinUploadStatus = SkinUploadStatus.Done

    private fun wardrobe(appearance: AccountAppearance = AccountAppearance(), players: PlayerSkins = this.players) = Wardrobe(
        library = SkinLibrary(root.resolve("skins"), Json),
        standard = { listOf(StandardSkins.StandardSkin("Steve", false, steve)) },
        players = players,
        appearances = object : AccountAppearances {
            override suspend fun of(account: AccountName, again: Boolean) = appearance
        },
        scope = scope,
    )

    private val dressing = Dressing(
        session,
        choose = { asked ->
            chosen += asked
            uploads.value = mapOf(asked.providerKey to SkinUploadView(asked.ticket, answer))
        },
        upload = { asked ->
            sent += asked
            uploads.value = mapOf(asked.providerKey to SkinUploadView(asked.ticket, answer))
        },
        uploads = uploads,
    )

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() {
        scope.cancel()
        root.deleteRecursively()
    }

    private suspend fun <T> StateFlow<T>.until(what: (T) -> Boolean): T = withTimeout(5_000) { first(what) }
    private suspend fun Wardrobe.until(what: (WardrobeView) -> Boolean): WardrobeView = withTimeout(5_000) { view.filterNotNull().first(what) }

    private fun playing(name: String = "player", provider: String = AccountKeys.SMARTYCRAFT, uuid: String = "") {
        session.value = SessionState.SignedIn(SessionView(name, uuid, provider, offline = false))
    }

    private fun add(colour: Int, kind: LookKind = LookKind.Skin, narrow: Boolean = false) = AddLook(png(colour, narrow = narrow), "a look", kind, "t$colour$kind")

    @Test
    fun `with nobody signed in the skins are there and nothing is sent`() = runBlocking {
        val wardrobe = wardrobe()
        val view = wardrobe.until { true }
        assertEquals(listOf("standard:steve"), view.standard.map { it.id })
        assertNull(view.account)
        wardrobe.wear(WearLook("standard:steve", "t"))
        assertEquals(SkinUploadStatus.Failed(SkinUploadStatus.Failed.NO_SESSION), wardrobe.wearing.until { it != null }?.status)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `a picture taken in is a look by the time its id is told, and its arms are read off it`() = runBlocking {
        val wardrobe = wardrobe()
        wardrobe.add(add(BLUE, narrow = true))
        val id = wardrobe.added.until { it != null }?.lookId!!
        val look = wardrobe.view.value!!.look(id)!!
        assertTrue(look.slim)
        assertFalse(look.standard)
        wardrobe.rename(RenameLook(id, "blue"))
        assertEquals("blue", wardrobe.until { it.look(id)?.name == "blue" }.look(id)?.name)
        wardrobe.remove(id)
        wardrobe.until { it.look(id) == null }
        assertFalse(Path.of(look.texture).exists())
    }

    @Test
    fun `the same picture taken in twice is one look`() = runBlocking {
        val wardrobe = wardrobe()
        wardrobe.add(add(BLUE))
        val first = wardrobe.added.until { it != null }
        wardrobe.add(AddLook(png(BLUE), "again", LookKind.Skin, "second"))
        assertEquals(first?.lookId, wardrobe.added.until { it?.ticket == "second" }?.lookId)
        assertEquals(1, wardrobe.view.value!!.skins.size)
    }

    @Test
    fun `what is no skin is refused and says why`() = runBlocking {
        val wardrobe = wardrobe()
        wardrobe.add(AddLook(byteArrayOf(1, 2), "x", LookKind.Skin, "bytes"))
        assertEquals(AddedView.NOT_A_PICTURE, wardrobe.added.until { it?.ticket == "bytes" }?.refusal)
        wardrobe.add(AddLook(png(BLUE, 100, 70), "x", LookKind.Skin, "size"))
        assertEquals(AddedView.WRONG_SIZE, wardrobe.added.until { it?.ticket == "size" }?.refusal)
        wardrobe.add(AddLook(png(BLUE, 4160, 4160), "x", LookKind.Skin, "large"))
        assertEquals(AddedView.WRONG_SIZE, wardrobe.added.until { it?.ticket == "large" }?.refusal, "more pixels than are ever decoded")
        assertTrue(wardrobe.view.value!!.skins.isEmpty())
    }

    @Test
    fun `the largest HD skin is taken in`() = runBlocking {
        val wardrobe = wardrobe()
        wardrobe.add(AddLook(png(BLUE, 4096, 4096), "HD", LookKind.Skin, "hd"))
        val added = withTimeout(30_000) { wardrobe.added.first { it?.ticket == "hd" } }
        assertNull(added?.refusal)
        assertEquals(1, wardrobe.view.value!!.skins.size)
    }

    @Test
    fun `what the account wears is taken in and is the one worn`() = runBlocking {
        players.file(PlayerRef("player")).writeBytes(png(GREEN))
        val wardrobe = wardrobe(AccountAppearance(Permitted.Yes))
        wardrobe.meet(dressing)
        playing()
        val view = wardrobe.until { it.wornSkin != null }
        assertEquals(listOf("player"), view.skins.map { it.name })
        assertEquals(view.skins.single().id, view.wornSkin)
        assertEquals("player", view.account?.name)
        assertEquals(CapeStanding.Allowed, view.capeStanding)
    }

    @Test
    fun `an account wearing a standard skin brings no copy of it in`() = runBlocking {
        players.file(PlayerRef("player")).writeBytes(png(RED))
        val wardrobe = wardrobe()
        wardrobe.meet(dressing)
        playing()
        assertEquals("standard:steve", wardrobe.until { it.wornSkin != null }.wornSkin)
        assertTrue(wardrobe.view.value!!.skins.isEmpty())
    }

    @Test
    fun `an account with no skin of its own wears a standard one, and one nobody knows about wears nothing known`() = runBlocking {
        val bare = wardrobe(AccountAppearance(bare = true))
        bare.meet(dressing)
        playing()
        assertEquals("standard:steve", bare.until { it.wornSkin != null }.wornSkin)
        val unknown = wardrobe()
        unknown.meet(dressing)
        unknown.until { it.account != null }
        Thread.sleep(200)
        assertNull(unknown.view.value?.wornSkin)
    }

    @Test
    fun `whoever is playing is dressed, and the one before leaves nothing on them`() = runBlocking {
        players.file(PlayerRef("player")).writeBytes(png(GREEN))
        val wardrobe = wardrobe()
        wardrobe.meet(dressing)
        playing()
        wardrobe.until { it.wornSkin != null }
        playing("Gamer", AccountKeys.MICROSOFT, "aaaa")
        val view = wardrobe.until { it.account?.provider == AccountKeys.MICROSOFT }
        assertNull(view.wornSkin)
        wardrobe.wear(WearLook("standard:steve", "t"))
        wardrobe.wearing.until { it?.ticket == "t" && it.status == SkinUploadStatus.Done }
        assertEquals(AccountKeys.MICROSOFT to true, sent.single().let { it.providerKey to it.asSignedIn })
    }

    @Test
    fun `capes a service gives are chosen between and taken off`() = runBlocking {
        players.picture("x", "cape_a.png")
        cache.resolve("cape_a.png").writeBytes(png(GREEN))
        val wardrobe = wardrobe(AccountAppearance(Permitted.Yes, capes = listOf(OwnedCape("c1", "Migrator", "https://t.example/a", worn = false))))
        wardrobe.meet(dressing)
        playing("Gamer", AccountKeys.MICROSOFT, "aaaa")
        val view = wardrobe.until { it.capeStanding == CapeStanding.Given }
        assertEquals(listOf("Migrator"), view.capes.map { it.name })
        wardrobe.wear(WearLook(view.capes.single().id, "t"))
        wardrobe.until { it.wornCape != null }
        wardrobe.wearing.until { it?.ticket == "t" && it.status == SkinUploadStatus.Done }
        wardrobe.takeOffCape()
        wardrobe.until { it.wornCape == null }
        assertEquals(listOf("c1", null), chosen.map { it.capeId })
        assertTrue(sent.isEmpty())
    }

    /** Players whose pictures a server answers: [capes] by address, and nothing at any other. */
    private fun serving(capes: Map<String, ByteArray>) = PlayerSkins(
        HttpClientProvider {
            HttpClient(MockEngine { request ->
                capes[request.url.toString()]?.let { respond(it, HttpStatusCode.OK) } ?: respond(ByteArray(0), HttpStatusCode.NotFound)
            })
        },
        cache,
        textureOf = { _, _ -> null },
    )

    @Test
    fun `the cape an account wears at its service is taken in and worn, even where it may not set one`() = runBlocking {
        val address = "https://bridge.example/cloaks/player.png"
        val wardrobe = wardrobe(AccountAppearance(Permitted.No, capeUrl = address), serving(mapOf(address to png(GREEN, 64, 32))))
        wardrobe.meet(dressing)
        playing()
        val view = wardrobe.until { it.wornCape != null }
        assertEquals(CapeStanding.Refused, view.capeStanding)
        assertEquals(view.capes.single().id, view.wornCape)
        assertEquals("player", view.capes.single().name)
    }

    @Test
    fun `a service that says the account wears no cape outweighs the one last put on from here`() = runBlocking {
        val first = wardrobe()
        first.meet(dressing)
        playing()
        first.until { it.account != null }
        first.add(add(GREEN, LookKind.Cape))
        val cape = first.added.until { it?.lookId != null }?.lookId!!
        first.wear(WearLook(cape, "on"))
        first.wearing.until { it?.ticket == "on" && it.status == SkinUploadStatus.Done }
        assertEquals(cape, first.view.value?.wornCape)

        val later = wardrobe(AccountAppearance(Permitted.No, capeUrl = "https://bridge.example/cloaks/player.png"), serving(emptyMap()))
        later.meet(dressing)
        val view = later.until { it.account != null && it.wornCape == null }
        assertEquals(listOf(cape), view.capes.map { it.id }, "the cape stays in the wardrobe, only not as the one worn")
    }

    @Test
    fun `a look put on is worn once the server took it, and a cape goes as a cape`() = runBlocking {
        val wardrobe = wardrobe()
        wardrobe.meet(dressing)
        playing()
        wardrobe.until { it.account != null }
        wardrobe.add(add(BLUE, narrow = true))
        val skin = wardrobe.added.until { it != null }?.lookId!!
        wardrobe.add(add(GREEN, LookKind.Cape))
        val cape = wardrobe.added.until { it?.lookId != null && it.lookId != skin }?.lookId!!

        wardrobe.wear(WearLook(skin, "one"))
        wardrobe.wearing.until { it?.ticket == "one" && it.status == SkinUploadStatus.Done }
        assertEquals(skin, wardrobe.view.value?.wornSkin)
        wardrobe.wear(WearLook(cape, "two"))
        wardrobe.wearing.until { it?.ticket == "two" && it.status == SkinUploadStatus.Done }
        assertEquals(cape, wardrobe.view.value?.wornCape)
        assertEquals(listOf(false to true, true to false), sent.map { it.cape to it.slim })

        wardrobe.wear(WearLook("standard:steve", "three"))
        wardrobe.wearing.until { it?.ticket == "three" && it.status == SkinUploadStatus.Done }
        assertEquals("standard:steve", wardrobe.view.value?.wornSkin)
    }

    @Test
    fun `a look the server refused is not worn`() = runBlocking {
        answer = SkinUploadStatus.Failed(SkinUploadStatus.Failed.HD_NOT_ALLOWED)
        val wardrobe = wardrobe()
        wardrobe.meet(dressing)
        playing()
        wardrobe.until { it.account != null }
        wardrobe.wear(WearLook("standard:steve", "t"))
        assertEquals(answer, wardrobe.wearing.until { it?.status is SkinUploadStatus.Failed }?.status)
        assertNull(wardrobe.view.value?.wornSkin)
    }

    private companion object {
        const val RED = 0xFFCC2020.toInt()
        const val GREEN = 0xFF20CC20.toInt()
        const val BLUE = 0xFF2020CC.toInt()
    }
}
