package dev.hivens.wardrobe

import dev.hivens.accounts.api.CapeChoice
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SkinUpload
import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.accounts.api.SkinUploadView
import dev.hivens.accounts.api.outcomeOf
import dev.hivens.accounts.api.AccountAppearance
import dev.hivens.accounts.api.AccountAppearances
import dev.hivens.accounts.api.AccountName
import dev.hivens.accounts.api.Permitted
import dev.hivens.clock.Clock
import dev.hivens.clock.SystemClock
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterLimits
import dev.hivens.raster.api.Rasters
import dev.hivens.wardrobe.api.AddLook
import dev.hivens.wardrobe.api.AddedView
import dev.hivens.wardrobe.api.CapeStanding
import dev.hivens.wardrobe.api.LookKind
import dev.hivens.wardrobe.api.LookView
import dev.hivens.wardrobe.api.PlayerRef
import dev.hivens.wardrobe.api.PlayerSkinView
import dev.hivens.wardrobe.api.RenameLook
import dev.hivens.wardrobe.api.WardrobeView
import dev.hivens.wardrobe.api.WearLook
import dev.hivens.wardrobe.api.WearingView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.slf4j.LoggerFactory
import java.util.UUID
import kotlin.io.path.readBytes

/** The accounts as the wardrobe reads them: who is playing, and putting a look on them with how that went. */
internal class Dressing(
    val session: StateFlow<SessionState>,
    val upload: (SkinUpload) -> Unit,
    val choose: (CapeChoice) -> Unit,
    val uploads: StateFlow<Map<String, SkinUploadView>>,
)

/**
 * The wardrobe itself: what there is, what is worn, and changing either.
 *
 * Everything here runs on [scope], the app's, and not on whoever asked: an upload the server took is seen through and
 * written down even when the person has left the page. What changes the library runs one at a time.
 */
internal class Wardrobe(
    private val library: SkinLibrary,
    private val standard: suspend () -> List<StandardSkins.StandardSkin>,
    private val players: PlayerSkins,
    private val appearances: AccountAppearances?,
    private val scope: CoroutineScope,
    private val clock: Clock = SystemClock,
    private val rasters: Rasters? = Rasters.found,
) {
    private val log = LoggerFactory.getLogger(Wardrobe::class.java)
    private val _view = MutableStateFlow<WardrobeView?>(null)
    private val _wearing = MutableStateFlow<WearingView?>(null)
    private val _added = MutableStateFlow<AddedView?>(null)

    val view: StateFlow<WardrobeView?> = _view.asStateFlow()
    val wearing: StateFlow<WearingView?> = _wearing.asStateFlow()
    val added: StateFlow<AddedView?> = _added.asStateFlow()

    private val changes = Mutex()

    /**
     * Where the changes run: one at a time, and in the order they were asked for.
     *
     * The lock alone kept two changes from running together but not their order. Launched on the whole IO pool,
     * whichever reached the lock first went first, so taking the account in could run before the standard skins were
     * read: the view then had somebody to dress and nothing standard to dress them in, a standard look put on was
     * refused as unreadable, and one with no skin of their own was never dressed. On one thread the changes start in
     * the order they were launched and wait for the lock in that order.
     */
    private val inOrder = Dispatchers.IO.limitedParallelism(1)
    private var dressing: Dressing? = null

    // Guarded by [changes].
    private var account: PlayerRef? = null
    private var capes = CapeStanding.Unknown
    private var standardLooks: List<LookView> = emptyList()
    private var standardPrints: Map<String, String> = emptyMap()
    private var worn: String? = null

    /** The capes the account was given, null where a person brings their own, and which of them is worn. */
    private var given: List<LookView>? = null
    private var wornGiven: String? = null

    /**
     * Where a person brings their own capes: the one the service says the account wears, null for none, once
     * [capeKnown]. Until then the one last put on from here stands for it.
     */
    private var wornAtService: String? = null
    private var capeKnown = false
    private val slim = HashMap<String, Boolean>()

    init {
        change("read the wardrobe") {
            // A library that cannot be written costs its own fingerprints and not the standard skins.
            if (rasters != null) {
                runCatching { library.refingerprint { bytes -> decode(bytes)?.fingerprint() } }.onFailure { log.warn("Could not renew the fingerprints of the skins", it) }
            }
            val read = standard().mapNotNull { skin ->
                val raster = runCatching { decode(skin.file.readBytes()) }.getOrNull() ?: return@mapNotNull null
                val look = LookView("$STANDARD${skin.name.lowercase()}", skin.name, LookKind.Skin, skin.file.toString(), raster.isSlim, standard = true)
                look to raster.fingerprint()
            }
            standardLooks = read.map { it.first }
            standardPrints = read.associate { (look, print) -> print to look.id }
        }
    }

    /** Hands over the accounts, once: a wardrobe with none shows everything and dresses nobody. */
    fun meet(accounts: Dressing) {
        synchronized(this) {
            if (dressing != null) return
            dressing = accounts
        }
        scope.launch {
            // While the start is still finding out who is playing nobody is undressed for it.
            accounts.session.filter { it != SessionState.Resolving }
                .map { state -> (state as? SessionState.SignedIn)?.session?.takeUnless { it.offline }?.let { PlayerRef(it.name, it.providerKey, it.uuid) } }
                .distinctUntilChanged().collectLatest(::dresses)
        }
    }

    /**
     * Somebody else is playing, or the first one is. What they wear at their service is the person's real look and may
     * be in no wardrobe yet, so it is taken in, told from what is there by its pixels, and marked as the one worn. One
     * who has no skin there wears a standard one, as the game shows them.
     */
    private suspend fun dresses(next: PlayerRef?) {
        change("take the account in") {
            account = next
            capes = CapeStanding.Unknown
            worn = null
            given = null
            wornGiven = null
            wornAtService = null
            capeKnown = false
        }.join()
        if (next == null) return
        val look = runCatching { appearances?.of(AccountName(next.provider, next.name, next.uuid)) }.getOrNull() ?: AccountAppearance()
        val owned = look.capes?.mapNotNull { cape ->
            val file = players.picture(cape.url, "cape_${cape.url.substringAfterLast('/').filter(Char::isLetterOrDigit).take(64)}.png") ?: return@mapNotNull null
            LookView("$GIVEN${cape.id}", cape.name, LookKind.Cape, file.toString(), slim = false, standard = true)
        }
        val skin = players.find(next)
        // The cape worn at the service, read like the skin and whatever the account may do: a service can leave a
        // cape on an account that may no longer set one. Fetched afresh, since the address stays when the cape changes.
        val cape = look.capeUrl?.takeIf { owned == null }?.let { players.current(it, "worn_cape_${next.key.filter(Char::isLetterOrDigit).take(64)}.png") }
        change("take in what the account wears") {
            if (account != next) return@change
            given = owned
            wornGiven = look.capes?.firstOrNull { it.worn }?.let { "$GIVEN${it.id}" }
            capes = if (owned != null) CapeStanding.Given else when (look.capePermitted) {
                Permitted.Yes -> CapeStanding.Allowed
                Permitted.No -> CapeStanding.Refused
                Permitted.Unknown -> CapeStanding.Unknown
            }
            when (cape) {
                is PlayerSkins.Fetched.Picture -> decode(cape.png)?.let { raster ->
                    wornAtService = library.addUnique(cape.png, next.name, slim = false, now = clock.nowMillis(), sha = raster.fingerprint(), kind = SkinLibrary.Kind.Cape).id
                    capeKnown = true
                }
                PlayerSkins.Fetched.None -> capeKnown = true
                PlayerSkins.Fetched.Unreachable, null -> Unit
            }
            val print = skin?.let(::decode)?.fingerprint()
            worn = when {
                print != null -> standardPrints[print] ?: library.addUnique(skin, next.name, slim = false, now = clock.nowMillis(), sha = print).id
                // None at the service, or an address with nothing at it. One nobody could be asked about stays unknown.
                look.bare || look.skinUrl != null && players.views.value[next.key]?.status == PlayerSkinView.Status.None -> standardLooks.firstOrNull()?.id
                else -> null
            }
        }
    }

    fun wear(request: WearLook) {
        val look = view.value?.look(request.lookId)
        val accounts = dressing
        val dressed = view.value?.account
        fun stands(status: SkinUploadStatus) {
            _wearing.value = WearingView(request.lookId, request.ticket, status)
        }
        if (look == null) return stands(SkinUploadStatus.Failed(SkinUploadStatus.Failed.UNREADABLE))
        if (accounts == null || dressed == null) return stands(SkinUploadStatus.Failed(SkinUploadStatus.Failed.NO_SESSION))
        if (_wearing.value?.status == SkinUploadStatus.Uploading) return
        stands(SkinUploadStatus.Uploading)
        scope.launch {
            val ticket = UUID.randomUUID().toString()
            val given = look.id.startsWith(GIVEN)
            if (given) accounts.choose(CapeChoice(dressed.provider, look.id.removePrefix(GIVEN), ticket, asSignedIn = true))
            else accounts.upload(SkinUpload(dressed.provider, look.texture, cape = look.kind == LookKind.Cape, slim = look.slim, ticket = ticket, asSignedIn = true))
            val ended = accounts.uploads.outcomeOf(dressed.provider, ticket)
            if (ended == SkinUploadStatus.Done) {
                change("write down what is worn") {
                    if (account == dressed) {
                        if (look.kind == LookKind.Skin) worn = look.id
                        if (given) wornGiven = look.id
                        else if (look.kind == LookKind.Cape && capeKnown) wornAtService = look.id
                    }
                    if (!look.standard) library.markApplied(look.id, clock.nowMillis())
                }.join()
            }
            stands(ended)
            if (ended == SkinUploadStatus.Done && look.kind == LookKind.Skin) players.find(dressed, again = true)
        }
    }

    /** Takes off the cape the account was given. Where a person brings their own there is nothing to take one off with. */
    fun takeOffCape() {
        val accounts = dressing ?: return
        val dressed = view.value?.takeIf { it.capeStanding == CapeStanding.Given && it.wornCape != null }?.account ?: return
        if (_wearing.value?.status == SkinUploadStatus.Uploading) return
        _wearing.value = WearingView("", "", SkinUploadStatus.Uploading)
        scope.launch {
            val ticket = UUID.randomUUID().toString()
            accounts.choose(CapeChoice(dressed.provider, null, ticket, asSignedIn = true))
            val ended = accounts.uploads.outcomeOf(dressed.provider, ticket)
            if (ended == SkinUploadStatus.Done) change("take the cape off") { if (account == dressed) wornGiven = null }.join()
            _wearing.value = WearingView("", "", ended)
        }
    }

    fun add(request: AddLook) {
        var ended = AddedView(request.ticket, refusal = AddedView.NOT_KEPT)
        val work = change("take a look in") {
            val raster = decode(request.png)
            ended = when {
                raster == null -> AddedView(request.ticket, refusal = if (tooLarge(request.png)) AddedView.WRONG_SIZE else AddedView.NOT_A_PICTURE)
                request.kind == LookKind.Skin && !raster.isSkin -> AddedView(request.ticket, refusal = AddedView.WRONG_SIZE)
                else -> AddedView(
                    request.ticket,
                    library.addUnique(request.png, request.name, slim = false, now = clock.nowMillis(), sha = raster.fingerprint(), kind = request.kind.kept).id,
                )
            }
        }
        // After the look is in the view, so whoever reads the id here finds the look there.
        scope.launch {
            work.join()
            _added.value = ended
        }
    }

    fun rename(request: RenameLook) {
        change("rename a look") { library.rename(request.lookId, request.name) }
    }

    fun remove(lookId: String) {
        change("remove a look") { library.delete(lookId) }
    }

    /** Runs [block] after every change before it and shows the wardrobe as it is then, whatever came of it. */
    private fun change(what: String, block: suspend () -> Unit) = scope.launch(inOrder) {
        changes.withLock {
            runCatching { block() }.onFailure { log.error("Could not {}", what, it) }
            _view.value = read()
        }
    }

    private fun read(): WardrobeView {
        fun looks(kind: LookKind) = library.list(kind.kept).map { entry ->
            LookView(entry.id, entry.name, kind, library.file(entry.id).toString(), slim.getOrPut(entry.id) { slimOf(entry) }, standard = false)
        }
        return WardrobeView(
            skins = looks(LookKind.Skin),
            standard = standardLooks,
            capes = given ?: looks(LookKind.Cape),
            wornSkin = worn,
            wornCape = when {
                given != null -> wornGiven
                capeKnown -> wornAtService
                else -> library.activeId(SkinLibrary.Kind.Cape)
            },
            account = account,
            capeStanding = capes,
        )
    }

    private fun slimOf(entry: SkinLibrary.Entry): Boolean =
        entry.kind == SkinLibrary.Kind.Skin && library.bytes(entry.id)?.let(::decode)?.isSlim == true

    private fun decode(bytes: ByteArray): Raster? = rasters?.decode(bytes)

    /** Whether [bytes] are a picture of more pixels than [decode] takes, by its header. */
    private fun tooLarge(bytes: ByteArray): Boolean = (rasters?.measure(bytes)?.pixels ?: 0) > RasterLimits.Default.maxPixels

    private val LookKind.kept: SkinLibrary.Kind get() = if (this == LookKind.Cape) SkinLibrary.Kind.Cape else SkinLibrary.Kind.Skin

    private companion object {
        const val STANDARD = "standard:"
        const val GIVEN = "given:"
    }
}
