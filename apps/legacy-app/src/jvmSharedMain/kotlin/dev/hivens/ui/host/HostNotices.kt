package dev.hivens.ui.host

import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.NoticesKeys
import dev.hivens.scope.LevelScope
import org.slf4j.LoggerFactory

/**
 * The board the host posts on outside a composition, as whatever keeps the notices answers it at [app]'s level, looked
 * up each time, since the level is up only once the host is. Null where nothing answers, and what was to be posted is
 * then in the log of whoever wanted to.
 */
internal class HostNotices(private val app: () -> LevelScope) {
    fun board(): Notices? = try {
        app().find(NoticesKeys.Board)?.state?.value
    } catch (e: Exception) {
        log.warn("The board of notices could not be had, so nothing is posted on it", e)
        null
    }

    private companion object {
        val log = LoggerFactory.getLogger(HostNotices::class.java)
    }
}
