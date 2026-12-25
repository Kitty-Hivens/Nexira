package dev.hivens.media.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.nx.NxProgressBar
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoFetchKeys

/** Asks for the file of [url], holds it while this is there and says how far it is. [VideoFetch.Elsewhere] in a build that fetches nothing. */
@Composable
internal fun rememberFetch(url: String): VideoFetch {
    val fetch = rememberScopedCommand(VideoFetchKeys.Fetch) ?: return VideoFetch.Elsewhere
    val fetches = rememberScopedSource(VideoFetchKeys.Fetches).valueOrNull()
    val hold = rememberScopedCommand(VideoFetchKeys.Hold)
    val release = rememberScopedCommand(VideoFetchKeys.Release)
    DisposableEffect(url) {
        hold?.invoke(url)
        onDispose { release?.invoke(url) }
    }
    // What an earlier asking came to is no answer to this one.
    var asked by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        fetch(url)
        asked = true
    }
    return fetches?.get(url)?.takeIf { asked } ?: VideoFetch.Waiting
}

/** The step of a wait in words, with how much has come where that is known. */
@Composable
internal fun stateOf(fetch: VideoFetch.Running): String {
    val s = strings(MediaApi.ID)
    return listOfNotNull(stepOf(fetch, s), amountOf(fetch, s)).joinToString(" \u2022 ")
}

/** What the wait is made of: the step in words, how far it is, how much has come, and the way to stop it. */
@Composable
internal fun FetchStatus(fetch: VideoFetch.Running, modifier: Modifier = Modifier, onStop: (() -> Unit)?) {
    val s = strings(MediaApi.ID)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NxText(stepOf(fetch, s), color = NxMedia.ink.copy(alpha = 0.85f), style = NxType.bodySmall)
        NxProgressBar(progress = fetch.fraction, modifier = Modifier.width(180.dp), trackColor = NxMedia.ink.copy(alpha = 0.25f))
        amountOf(fetch, s)?.let { NxText(it, color = NxMedia.ink.copy(alpha = 0.6f), style = NxType.labelSmall) }
        if (onStop != null) LinkText(s.text("videoCancelDownload"), onStop)
    }
}

/** Words that act on a press, over a picture. Inset, so what answers the pointer is a plate behind them. */
@Composable
internal fun LinkText(label: String, onClick: () -> Unit) = NxText(
    text = label,
    color = NxMedia.ink,
    style = NxType.labelMedium.copy(textDecoration = TextDecoration.Underline),
    modifier = Modifier.clip(NxShapes.control).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp),
)

private fun stepOf(fetch: VideoFetch.Running, s: Strings): String = when (fetch) {
    VideoFetch.Waiting -> s.text("videoLoading")
    is VideoFetch.InstallingTool -> s.text("videoFetchingTool")
    VideoFetch.ReadingPage -> s.text("videoResolvingPage")
    is VideoFetch.Downloading -> s.text("videoDownloading")
}

/** What has come of how much, or what has come alone while the size is not known. */
private fun amountOf(fetch: VideoFetch.Running, s: Strings): String? {
    val (done, total) = when (fetch) {
        is VideoFetch.Downloading -> fetch.doneBytes to fetch.totalBytes
        is VideoFetch.InstallingTool -> fetch.doneBytes to fetch.totalBytes
        VideoFetch.Waiting, VideoFetch.ReadingPage -> return null
    }
    if (done <= 0L) return null
    return if (total > 0L) "${sizeOf(done, s)} / ${sizeOf(total, s)}" else sizeOf(done, s)
}

/** A size as a person reads it, in binary units and in this module's words. */
internal fun sizeOf(bytes: Long, s: Strings): String {
    val units = BYTE_UNITS.map { s.text(it) }
    if (bytes < 1024) return "$bytes ${units.first()}"
    var value = bytes.toDouble() / 1024.0
    var unit = 1
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return String.format(s.locale, "%.1f %s", value, units[unit])
}

private val BYTE_UNITS = listOf("byteUnitBytes", "byteUnitKilo", "byteUnitMega", "byteUnitGiga", "byteUnitTera")
