package dev.hivens.about.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.widget.api.rememberProps
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.update.api.LauncherOrigin
import dev.hivens.update.api.UpdateKeys
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable

@Serializable
data class AboutSystemProps(
    @PropLabel("widget.about.system.card.title") val title: String = "",
)

// OS / CPU / RAM / Java / Display info rows in one card.
// Per-row atomization would give the user editor freedom they would
// not actually exercise (no one hides "RAM" but keeps "CPU"), and
// would either explode into five mini-cards or leave bare rows
// floating with no visual grouping.
//
// The screen and the renderer come from the host on the desktop, which is the
// only thing that knows either, and from the composition's own context on a
// phone. Neither is in `needs`: both answer unknown where nothing published
// one, and a card that hid itself over a readout would hide the machine's
// facts with it.
@Widget(
    id = "about.system.card",
    displayName = "widget.about.system.card",
    propsClass = AboutSystemProps::class,
    needs = ["system.info"],
)
@Composable
fun AboutSystemCardWidget(instance: WidgetInstance) = NxSurface(SurfaceKind.Card, borderWidthDp = 1f) {
    AboutSystemCardWidgetBody(instance)
}

@Composable
private fun AboutSystemCardWidgetBody(instance: WidgetInstance) {
    val p = instance.rememberProps<AboutSystemProps>()
    val rows = rememberSystemRows() ?: return
    val s = strings(AboutPageModule.ID)

    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        SectionLabel(p.title.ifBlank { s.text("aboutSectionSystem") })
        Spacer(Modifier.height(12.dp))
        rows.forEach { InfoRow(it.icon, it.label, it.value) }
    }
}

/**
 * One fact about the machine as the page prints it: what it is, what it says, the same cut short to its point for the
 * handle of the colophon, and which side of the handle it stands on.
 */
internal data class SystemRow(val icon: IconKey, val label: String, val value: String, val short: String, val side: SystemSide)

/** What draws the launcher, and what runs it. */
internal enum class SystemSide { Drawing, Running }

/** The facts about the machine, as the card and the colophon print them, or null where nothing publishes them. */
@Composable
internal fun rememberSystemRows(): List<SystemRow>? {
    val facts = rememberScopedSource(HostSystemKeys.Facts).valueOrNull() ?: return null
    val displayInfo = rememberDisplayInfo()
    val renderer = rememberRendererInfo()
    val s = strings(AboutPageModule.ID)
    val origin = rememberScopedSource(UpdateKeys.Origin).valueOrNull()

    val c        = facts.cpu
    val physical = c.physicalCores
    val maxMhz   = c.maxMhz
    val minMhz   = c.minMhz
    val cpuValue = buildString {
        if (physical != null) append("$physical cores / ")
        append("${c.logicalThreads} threads")
        if (maxMhz != null) {
            val hi = "%.1f".format(maxMhz / 1000.0)
            val lo = minMhz?.let { "%.1f".format(it / 1000.0) }
            append(if (lo != null) " · $lo–$hi GHz" else " · $hi GHz")
        }
    }
    val ramValue = buildString {
        append(if (facts.ramMb > 0) "${facts.ramMb} MB" else "Unknown")
        facts.swapMb?.takeIf { it > 0 }?.let { append(" · swap $it MB") }
    }
    val ramShort = if (facts.ramMb > 0) "${(facts.ramMb + MB_PER_GB / 2) / MB_PER_GB} GB" else "?"
    return listOfNotNull(
        origin?.let { originRow(it, s) },
        SystemRow(NxIcon.Computer, s.text("aboutOs"), facts.os, facts.os.substringBefore(" ("), SystemSide.Running),
        SystemRow(NxIcon.Memory, "CPU", cpuValue, "${c.logicalThreads} threads", SystemSide.Running),
        SystemRow(NxIcon.Storage, "RAM", ramValue, ramShort, SystemSide.Running),
        SystemRow(JAVA_ICON, "Java", "${facts.javaVersion} (${facts.javaVendor})", "Java ${facts.javaVersion}", SystemSide.Running),
        SystemRow(NxIcon.Tv, "Display", displayInfo, displayInfo, SystemSide.Drawing),
        SystemRow(NxIcon.Layers, s.text("aboutRenderer"), renderer, renderer, SystemSide.Drawing),
    )
}

/** Which launcher runs, the installed one or a set an update made over it, or null for one started from neither. */
internal fun originRow(origin: LauncherOrigin, s: Strings): SystemRow? {
    val set = origin.set
    val installed = origin.installed
    val label = s.text("aboutOrigin")
    return when {
        set != null && installed != null ->
            SystemRow(NxIcon.Download, label, s.text("aboutOriginSetOver", set, installed), s.text("aboutOriginSetShort"), SystemSide.Running)
        set != null -> SystemRow(NxIcon.Download, label, s.text("aboutOriginSet", set), s.text("aboutOriginSetShort"), SystemSide.Running)
        installed != null -> SystemRow(NxIcon.Download, label, s.text("aboutOriginInstalled", installed), s.text("aboutOriginInstalledShort"), SystemSide.Running)
        else -> null
    }
}

private const val MB_PER_GB = 1024L

/** Java's cup, asked of the icon look by its Material Symbols name, which the launcher's own set does not list. */
private val JAVA_ICON: IconKey = IconKey.named("coffee")
