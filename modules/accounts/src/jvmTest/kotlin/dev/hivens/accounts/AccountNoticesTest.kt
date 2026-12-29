package dev.hivens.accounts

import dev.hivens.i18n.api.Translator
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.NotifGlyph
import dev.hivens.notices.api.NotificationGroup
import dev.hivens.notices.api.Severity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

/** What went wrong with the session, as it stands on the board. The words are shown by their keys. */
class AccountNoticesTest {

    /** The title and the body of every notice up, by its source. */
    private class Board : Notices {
        val up = LinkedHashMap<String, Pair<String, String?>>()
        override val groups = MutableStateFlow<List<NotificationGroup>>(emptyList())
        override fun push(
            sourceKey: String, sender: String, iconUrl: String?, severity: Severity, kind: Kind, title: String,
            body: String?, progress: Float?, actions: List<NotifAction>, glyph: NotifGlyph?,
        ): String = sourceKey.also { up[it] = title to body }
        override fun dismiss(sourceKey: String) {
            up -= sourceKey
        }
    }

    private val board = Board()
    private val notices = AccountNotices { Translator.KEYS.strings("nexira.accounts") }

    @Test
    fun `what went wrong before there was a board is posted as it comes, and what was put right by then is not`() {
        notices.failed(AccountTrouble.SignIn, IllegalStateException("the settings could not be read"))
        notices.failed(AccountTrouble.SignOut, IllegalStateException())
        notices.cleared(AccountTrouble.SignOut)
        notices.postOn(board)
        assertEquals(mapOf<String, Pair<String, String?>>("accounts:sign-in" to ("trouble.signIn" to "the settings could not be read")), board.up)
    }

    @Test
    fun `each attempt that fails is told again, and one that works takes the notice back`() {
        notices.postOn(board)
        notices.failed(AccountTrouble.SignOut, IllegalStateException())
        board.dismiss("accounts:sign-out")
        notices.failed(AccountTrouble.SignOut, IllegalStateException())
        assertEquals(mapOf<String, Pair<String, String?>>("accounts:sign-out" to ("trouble.signOut" to "trouble.unknown")), board.up)
        notices.failed(AccountTrouble.NameKept, IllegalStateException("disk"))
        notices.cleared(AccountTrouble.SignOut)
        assertEquals(mapOf<String, Pair<String, String?>>("accounts:sign-out:name" to ("trouble.nameKept" to "trouble.nameKept.next")), board.up)
    }
}
