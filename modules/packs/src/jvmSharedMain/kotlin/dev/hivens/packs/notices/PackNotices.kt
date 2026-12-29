package dev.hivens.packs.notices

import dev.hivens.i18n.api.Strings
import dev.hivens.notices.api.Notices
import dev.hivens.packs.InstallSnapshot
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackUpdateView
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * Tells how the installs and the updates end. One for the app, and [postOn] starts it once: the key that calls it can be
 * made again, and a second collector would post every end twice.
 */
internal class PackNotices(
    private val installs: StateFlow<Map<String, InstallSnapshot>>,
    private val updates: StateFlow<Map<String, PackUpdateView>>,
    /** The packs whose builds are on screen. */
    private val lookedAt: StateFlow<Map<String, Int>>,
    private val packs: PackRepository,
    private val iconOf: (PackInstance) -> String?,
    private val strings: () -> Strings,
    private val loaderName: (String) -> String,
    private val scope: CoroutineScope,
) {
    private val started = AtomicBoolean(false)

    fun postOn(board: Notices) {
        if (!started.compareAndSet(false, true)) return
        InstallNotices(installs, board, strings, loaderName).start(scope)
        UpdateNotices(updates, lookedAt, packs, board, iconOf, strings).start(scope)
    }
}
