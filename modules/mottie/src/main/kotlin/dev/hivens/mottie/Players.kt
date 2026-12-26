package dev.hivens.mottie

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.wardrobe.api.AskPlayer
import dev.hivens.wardrobe.api.PlayerRef
import dev.hivens.wardrobe.api.WardrobeKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Path

/** Who is playing, whom else the person could play as, and what they look like. */
class Players(private val state: SessionState?, kept: List<AccountView>?, private val faces: Map<String, ImageBitmap>, private val fallback: ImageBitmap? = null) {
    val session: SessionView? = (state as? SessionState.SignedIn)?.session

    /** In an order of their own, so that choosing one moves nothing: the key has the active account of a provider first. */
    val accounts: List<AccountView> = kept.orEmpty().sortedWith(compareBy({ it.providerKey }, { it.name.lowercase() }))

    /** Nobody is signed in and nobody is kept, known and not merely not read yet. */
    val nobody: Boolean = state == SessionState.SignedOut && kept?.isEmpty() == true

    /** The active account of each provider, which is the one a removal takes. */
    private val active: Collection<AccountView> = kept.orEmpty().distinctBy { it.providerKey }

    /**
     * Whether [account] can only be let go of: its provider is none of [offered], what this build signs in with, null while
     * that is not known. One at a time, since a removal takes the active account of a provider.
     */
    fun leftBehind(account: AccountView, offered: List<ProviderView>?): Boolean = offered != null && offered.none { it.key == account.providerKey } && account in active

    /** The kept account that is playing, null for one that was not kept. */
    val playing: AccountView? = session?.let { now -> accounts.find { it.isOf(now) } }

    /** The skin of [account], a standard one where it has none, and null until anything is known. */
    fun face(account: AccountView?): ImageBitmap? = account?.let { faces[it.player.key] ?: fallback }
}

internal val AccountView.player: PlayerRef get() = PlayerRef(name, providerKey, uuid)

/** Whether [session] is this account's. Its id is the player's uuid, or the name where there is none. */
internal fun AccountView.isOf(session: SessionView): Boolean =
    providerKey == session.providerKey && accountId == session.uuid.ifBlank { session.name }

/** Read where the launcher is and not where the card is, since reading the session is what signs the stored account in. */
@Composable
fun rememberPlayers(looks: Looks?): Players {
    val state = rememberScopedSource(AccountKeys.Session).valueOrNull()
    val accounts = rememberScopedSource(AccountKeys.Accounts).valueOrNull()
    val skins = rememberScopedSource(WardrobeKeys.Players).valueOrNull().orEmpty()
    val ask = rememberScopedCommand(WardrobeKeys.AskPlayer)
    val asked = accounts.orEmpty().map { it.player }.sortedBy { it.key }
    LaunchedEffect(asked) { asked.forEach { ask?.invoke(AskPlayer(it)) } }
    val read = remember { mutableStateMapOf<String, ImageBitmap>() }
    val revisions = remember { HashMap<String, Long>() }
    LaunchedEffect(skins) {
        for ((name, skin) in skins) {
            val file = skin.texture ?: continue
            if (revisions[name] == skin.revision) continue
            withContext(Dispatchers.IO) { decode(Path.of(file)) }?.let { read[name] = it; revisions[name] = skin.revision }
        }
    }
    // A skin put on here is known to the wardrobe before the server's copy is asked for again.
    val dressed = looks?.account
    val worn = looks?.wornSkin?.picture
    return Players(state, accounts, if (dressed != null && worn != null) read + (dressed.key to worn) else read.toMap(), looks?.fallback?.picture)
}

/** What the service of [provider] calls itself, or what an identity with no service behind it is called. */
@Composable
internal fun serviceOf(provider: String): String =
    if (provider == AccountKeys.OFFLINE) Words["provider.offline"]
    else rememberScopedSource(AccountKeys.Providers).valueOrNull()?.firstOrNull { it.key == provider }?.name ?: provider
