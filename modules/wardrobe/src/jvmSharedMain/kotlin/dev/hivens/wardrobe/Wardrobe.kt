package dev.hivens.wardrobe

import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.SkinUpload
import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.accounts.api.SkinUploadView
import dev.hivens.accounts.api.outcomeOf
import dev.hivens.auth.AccountAppearances
import dev.hivens.auth.Permitted
import dev.hivens.clock.Clock
import dev.hivens.clock.SystemClock
import dev.hivens.raster.decodeRaster
import dev.hivens.wardrobe.api.AddLook
import dev.hivens.wardrobe.api.AddedView
import dev.hivens.wardrobe.api.CapeStanding
import dev.hivens.wardrobe.api.LookKind
import dev.hivens.wardrobe.api.LookView
import dev.hivens.wardrobe.api.RenameLook
import dev.hivens.wardrobe.api.WardrobeView
import dev.hivens.wardrobe.api.WearLook
import dev.hivens.wardrobe.api.WearingView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.slf4j.LoggerFactory
import java.util.UUID
import kotlin.io.path.readBytes

/** The accounts as the wardrobe reads them: who there is, and putting a skin on one with how that went. */
internal class Dressing(
    val accounts: StateFlow<List<AccountView>?>,
    val upload: (SkinUpload) -> Unit,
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
    private val standard: () -> List<StandardSkins.StandardSkin>,
    private val players: PlayerSkins,
    private val appearances: AccountAppearances?,
    private val scope: CoroutineScope,
    private val clock: Clock = SystemClock,
) {
    private val log = LoggerFactory.getLogger(Wardrobe::class.java)
    private val _view = MutableStateFlow<WardrobeView?>(null)
    private val _wearing = MutableStateFlow<WearingView?>(null)
    private val _added = MutableStateFlow<AddedView?>(null)

    val view: StateFlow<WardrobeView?> = _view.asStateFlow()
    val wearing: StateFlow<WearingView?> = _wearing.asStateFlow()
    val added: StateFlow<AddedView?> = _added.asStateFlow()

    private val changes = Mutex()
    private var dressing: Dressing? = null

    // Guarded by [changes].
    private var account: String? = null
    private var capes = CapeStanding.Unknown
    private var standardLooks: List<LookView> = emptyList()
    private var standardPrints: Map<String, String> = emptyMap()
    private var wornStandard: String? = null
    private val slim = HashMap<String, Boolean>()

    init {
        change("read the wardrobe") {
            val read = standard().mapNotNull { skin ->
                val raster = runCatching { decodeRaster(skin.file.readBytes()) }.getOrNull() ?: return@mapNotNull null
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
            accounts.accounts.map { all -> all?.firstOrNull { it.providerKey == PROVIDER } }.distinctUntilChanged().collect(::dresses)
        }
    }

    /**
     * Another account, or the first one. What it wears on its server is the person's real look and may be in no
     * wardrobe yet, so it is taken in, told from what is there by its pixels, and marked as the one worn.
     *
     * The account's, and not whoever the launcher is signed in as: skins are asked for by name, and a name taken by
     * somebody else there would bring a stranger's skin in.
     */
    private suspend fun dresses(next: AccountView?) {
        change("take the account in") {
            account = next?.name
            capes = CapeStanding.Unknown
            wornStandard = null
        }.join()
        if (next == null) return
        val standing = when {
            // The account itself says it is in no clan, which costs no call.
            next.clanResolved && next.clan == null -> CapeStanding.Refused
            else -> when (runCatching { appearances?.of(next.name)?.capePermitted }.getOrNull()) {
                Permitted.Yes -> CapeStanding.Allowed
                Permitted.No -> CapeStanding.Refused
                Permitted.Unknown, null -> CapeStanding.Unknown
            }
        }
        val worn = players.find(next.name)
        change("take in what the account wears") {
            if (account != next.name) return@change
            capes = standing
            val print = worn?.let(::decodeRaster)?.fingerprint() ?: return@change
            wornStandard = standardPrints[print]
            if (wornStandard == null) {
                val entry = library.addUnique(worn, next.name, slim = false, now = clock.nowMillis(), sha = print)
                library.markApplied(entry.id, clock.nowMillis())
            }
        }
    }

    fun wear(request: WearLook) {
        val look = view.value?.look(request.lookId)
        val accounts = dressing
        val name = view.value?.account
        fun stands(status: SkinUploadStatus) {
            _wearing.value = WearingView(request.lookId, request.ticket, status)
        }
        if (look == null) return stands(SkinUploadStatus.Failed(SkinUploadStatus.Failed.UNREADABLE))
        if (accounts == null || name == null) return stands(SkinUploadStatus.Failed(SkinUploadStatus.Failed.NO_SESSION))
        if (_wearing.value?.status == SkinUploadStatus.Uploading) return
        stands(SkinUploadStatus.Uploading)
        scope.launch {
            val ticket = UUID.randomUUID().toString()
            accounts.upload(SkinUpload(PROVIDER, look.texture, cape = look.kind == LookKind.Cape, ticket = ticket))
            val ended = accounts.uploads.outcomeOf(PROVIDER, ticket)
            if (ended == SkinUploadStatus.Done) {
                change("write down what is worn") {
                    if (look.kind == LookKind.Skin) wornStandard = look.id.takeIf { look.standard }
                    if (!look.standard) library.markApplied(look.id, clock.nowMillis())
                }.join()
            }
            stands(ended)
            if (ended == SkinUploadStatus.Done && look.kind == LookKind.Skin) players.find(name, again = true)
        }
    }

    fun add(request: AddLook) {
        var ended = AddedView(request.ticket, refusal = AddedView.NOT_KEPT)
        val work = change("take a look in") {
            val raster = decodeRaster(request.png)
            ended = when {
                raster == null -> AddedView(request.ticket, refusal = AddedView.NOT_A_PICTURE)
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
    private fun change(what: String, block: suspend () -> Unit) = scope.launch(Dispatchers.IO) {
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
            capes = looks(LookKind.Cape),
            wornSkin = wornStandard ?: library.activeId(SkinLibrary.Kind.Skin),
            wornCape = library.activeId(SkinLibrary.Kind.Cape),
            account = account,
            capeStanding = capes,
        )
    }

    private fun slimOf(entry: SkinLibrary.Entry): Boolean =
        entry.kind == SkinLibrary.Kind.Skin && library.bytes(entry.id)?.let(::decodeRaster)?.isSlim == true

    private val LookKind.kept: SkinLibrary.Kind get() = if (this == LookKind.Cape) SkinLibrary.Kind.Cape else SkinLibrary.Kind.Skin

    private companion object {
        /** The one service whose accounts are dressed from here. */
        const val PROVIDER = AccountKeys.SMARTYCRAFT

        const val STANDARD = "standard:"
    }
}
