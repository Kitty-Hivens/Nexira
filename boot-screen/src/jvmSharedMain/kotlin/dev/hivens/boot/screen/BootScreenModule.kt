package dev.hivens.boot.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.boot.api.BootApi
import dev.hivens.boot.api.BootIdentity
import dev.hivens.boot.api.BootKeys
import dev.hivens.boot.api.BootProgress
import dev.hivens.boot.api.BootScreen
import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType
import dev.hivens.update.api.LinkQuality
import dev.hivens.update.api.UpdateApi
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateView
import dev.hivens.widget.api.BootAnswers
import dev.hivens.widget.api.BootValues
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.model.ApiVersion
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The launcher's own boot screen as the application carries it: compiled in, brought in by a document that names
 * [ID], and answered before the boot, which is when it is drawn.
 */
object BootScreenModule : CompiledModule {
    const val ID: String = "nexira.boot.screen"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(BootScreenModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(BootApi.ID to BootApi.VERSION)

    // The API's own object lives in its artifact's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(BootApi.ID to setOf(BootApi::class.java.name.substringBeforeLast('.')))
    // Its words, and the update a start waits for, which the boot hands it: drawn where they are there.
    override val uses: Map<String, ApiVersion> = mapOf(I18nApi.ID to I18nApi.VERSION, UpdateApi.ID to UpdateApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(BootScreenKeys)
    override val boot: BootAnswers = BootAnswers { BootValues.of { put(BootKeys.Screen, LauncherBootScreen) } }

    private const val NAME = "boot.screen.name"
}

/** [BootKeys.Screen] at the app level as well, the same screen the boot was drawn behind. */
object BootScreenKeys : KeyContribution {
    override val id: String = "boot.screen.keys"
    override val label: String = "Boot screen"

    override fun declare(keys: ModuleKeys) {
        keys.source(BootKeys.Screen, sample = { LauncherBootScreen }) { flowSource(MutableStateFlow(LauncherBootScreen)) }
    }
}

/** How wide the line is drawn, and the column of text under it. */
private val TRACK_WIDTH = 300.dp
private val TRACK_HEIGHT = 3.dp

/**
 * Where the mark's top sits, as a share of the height. Fixed, and the column hangs from it, so the mark, the name and
 * the line stay where they are whatever is drawn beneath them. The host draws a failed boot's mark at the same share.
 */
private const val HEAD_TOP = 0.38f

/**
 * The launcher's mark tinted in the ink, its name, one thin rounded line in the lead colour that fills as the boot
 * goes, and the step under way with its percent beneath. An update the start waits for is the same line, with one
 * line of what the connection does under it and starting now as a quiet link.
 */
object LauncherBootScreen : BootScreen {
    @Composable
    override fun Draw(progress: BootProgress, identity: BootIdentity) {
        val words = strings(BootScreenModule.ID)
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = maxHeight * HEAD_TOP)) {
                Image(identity.mark, contentDescription = null, colorFilter = ColorFilter.tint(NxInk.main), modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(18.dp))
                NxText(identity.name, style = NxType.titleLarge, color = NxInk.main, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(32.dp))
                val update = progress.update
                if (update == null) {
                    Line(progress.fraction, progress.step)
                } else {
                    Line(progress.updateFraction, updateLabel(words, update))
                    Column(Modifier.width(TRACK_WIDTH)) {
                        Spacer(Modifier.height(6.dp))
                        NxText(updateLine(words, update), style = NxType.bodySmall, color = NxInk.quiet.copy(alpha = 0.7f), fontFamily = NxType.mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(36.dp))
                    NxText(
                        words.text("boot.screen.startNow"),
                        style = NxType.bodySmall,
                        color = NxInk.main,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = progress.startNow).padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/** The line and what it stands for: the step under way at the start, how far along at the end. */
@Composable
private fun Line(fraction: Float, label: String) {
    Column(Modifier.width(TRACK_WIDTH)) {
        Box(Modifier.fillMaxWidth().height(TRACK_HEIGHT).clip(RoundedCornerShape(50)).background(NxInk.line)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(RoundedCornerShape(50)).background(NxColor.lead()))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            NxText(label, style = NxType.bodySmall, color = NxInk.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            NxText("${(fraction * 100).toInt()}%", style = NxType.bodySmall, color = NxInk.quiet, fontFamily = NxType.mono)
        }
    }
}

private fun updateLabel(words: Strings, view: UpdateView): String = when (view.phase) {
    is UpdatePhase.Fetching -> words.text("boot.screen.update", "v" + view.target.orEmpty())
    else -> words.text("boot.screen.check")
}

/** The line under an update's progress: how much, how fast, how long, or why it is slow. */
internal fun updateLine(words: Strings, view: UpdateView): String {
    val phase = view.phase as? UpdatePhase.Fetching ?: return words.text("boot.screen.assembling")
    val link = view.link
    val mb = { bytes: Long -> "%.1f".format(bytes / 1024.0 / 1024.0) }
    val parts = buildList {
        add(if (phase.total > 0) "${mb(phase.done)} / ${mb(phase.total)} MB" else "${mb(phase.done)} MB")
        link?.takeIf { it.smoothedBytesPerSecond > 0 }?.let { add("%.2f MB/s".format(it.smoothedBytesPerSecond / 1024.0 / 1024.0)) }
        when (link?.quality) {
            LinkQuality.Unstable -> add(words.text("boot.screen.linkUnstable"))
            LinkQuality.Slow -> add(words.text("boot.screen.linkSlow"))
            else -> link?.etaSeconds?.let { add(if (it >= 90) words.text("boot.screen.etaMinutes", (it + 30) / 60) else words.text("boot.screen.etaSeconds", it)) }
        }
    }
    return parts.joinToString("   ")
}
