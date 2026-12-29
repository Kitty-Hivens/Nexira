package dev.hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.packs.api.BuildsLook
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackUpdateView
import dev.hivens.packs.api.UpdateDirection
import dev.hivens.pages.api.PagesKeys
import dev.hivens.ui.nx.NxMetaChip
import dev.hivens.ui.nx.NxMetaChipTone
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import java.time.Duration
import java.time.Instant

/**
 * The pill for a build move waiting on [packId], or nothing when none is. Read from the
 * packs module's update statuses and routed to the versions screen, so every card that
 * carries it says the same thing and leads to the same place. Nothing where that module
 * is not brought in.
 */
@Composable
fun PendingUpdateBadge(
    packId: String,
    modifier: Modifier = Modifier,
    /** Over a picture by default; a row on a plane passes [NxMetaChipTone.Surface]. */
    tone: NxMetaChipTone = NxMetaChipTone.OnMedia,
) {
    val show = rememberScopedCommand(PagesKeys.Show)
    val statuses = rememberScopedSource(PackKeys.Updates).valueOrNull() ?: return
    val pending = statuses[packId] as? PackUpdateView.Pending ?: return
    UpdateBadgePill(
        isRollback = pending.direction == UpdateDirection.Older,
        onClick    = { show?.invoke(PackVersionsPage.show(packId)) },
        modifier   = modifier,
        tone       = tone,
    )
}

/** Counts the newer build of [packId] as seen for as long as this is composed, see [PackKeys.LookAtBuilds]. For a page that shows there is one. */
@Composable
fun BuildsOnScreen(packId: String) {
    val look = rememberScopedCommand(PackKeys.LookAtBuilds)
    DisposableEffect(look, packId) {
        look?.invoke(BuildsLook(packId, looking = true))
        onDispose { look?.invoke(BuildsLook(packId, looking = false)) }
    }
}

/** Compact pill for a pending build move, the sibling of the launch pill a library card carries in its corner. */
@Composable
private fun UpdateBadgePill(
    isRollback: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: NxMetaChipTone = NxMetaChipTone.OnMedia,
) {
    val s = strings(PackUiKitModule.ID)
    NxMetaChip(
        text     = if (isRollback) s.text("packVersionRollbackBadge") else s.text("packVersionUpdateBadge"),
        modifier = modifier,
        tone     = tone,
        dot      = if (isRollback) NxColor.status(Status.Warning) else NxColor.lead(),
        onClick  = onClick,
    )
}

/** When a pack was last played, in the words a card uses: "1 h ago", "never played". */
@Composable
fun lastPlayedLabel(lastPlayedEpoch: Long): String {
    val s = strings(PackUiKitModule.ID)
    if (lastPlayedEpoch <= 0L) return s.text("packCardNeverPlayed")
    val dur = Duration.between(Instant.ofEpochSecond(lastPlayedEpoch), Instant.now())
    return when {
        dur.toMinutes() < 1   -> s.text("packCardPlayedJustNow")
        dur.toHours()   < 1   -> s.text("packCardPlayedMinutesAgo", dur.toMinutes())
        dur.toDays()    < 1   -> s.text("packCardPlayedHoursAgo", dur.toHours())
        dur.toDays()    < 14  -> s.text("packCardPlayedDaysAgo", dur.toDays())
        else                  -> s.text("packCardPlayedLongAgo")
    }
}

/** How long a pack was played, in hours and minutes, and null where it was not. */
@Composable
fun playtimeLabel(seconds: Long): String? = strings(PackUiKitModule.ID).playtime(seconds)

internal fun Strings.playtime(seconds: Long): String? {
    val minutes = seconds / 60
    return when {
        minutes <= 0       -> null
        minutes < 60       -> text("packPlaytimeMinutes", minutes)
        minutes % 60 == 0L -> text("packPlaytimeHours", minutes / 60)
        else               -> text("packPlaytimeHoursMinutes", minutes / 60, minutes % 60)
    }
}
