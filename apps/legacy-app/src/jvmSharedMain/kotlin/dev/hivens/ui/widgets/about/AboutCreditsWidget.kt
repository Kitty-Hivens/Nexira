package dev.hivens.ui.widgets.about

import dev.hivens.about.page.SectionLabel
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.hivens.ui.BuildConfig
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxRow
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.widget.api.SystemKeys
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor

// Credits + technology list + license. Self-scrolls because the
// content is long; the surface does not impose a verticalScroll on
// the slot.
@Serializable
data class AboutCreditsProps(
    // Overrides only the top "Авторы" section header; the Технологии and
    // Лицензия sections stay localized.
    @PropLabel("widget.about.credits.title") val title: String = "",
)

// The ceiling is load-bearing rather than cosmetic: this widget scrolls its own
// content, and Compose refuses to measure a scrolling component against an
// unbounded height. The editor can put it in a slot that has none, and the
// renderer fills that silence from here.
@Widget(
    id = "about.credits",
    displayName = "widget.about.credits",
    propsClass = AboutCreditsProps::class,
    minWidth = 260, minHeight = 180,
    prefWidth = 320, prefHeight = 428,
    maxWidth = 720, maxHeight = 1200,
)
@Composable
fun AboutCreditsWidget(instance: WidgetInstance) = NxSurface(SurfaceKind.Card, borderWidthDp = 1f) {
    AboutCreditsWidgetBody(instance)
}

@Composable
private fun AboutCreditsWidgetBody(instance: WidgetInstance) {
    val p = instance.rememberProps<AboutCreditsProps>()
    val s = nexiraStrings()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        SectionLabel(p.title.ifBlank { s.text("aboutSectionCreator") })
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model              = "https://github.com/Kitty-Hivens.png?size=256",
                contentDescription = "Haru",
                modifier           = Modifier.size(46.dp).clip(CircleShape),
                contentScale       = ContentScale.Crop,
                filterQuality      = FilterQuality.High,
            )
            Spacer(Modifier.width(12.dp))
            Column {
                NxText(
                    text       = "Haru (Hivens)",
                    fontWeight = FontWeight.Bold,
                    color      = NxInk.main,
                )
                NxText(
                    text  = "Architect & Developer",
                    style = NxType.bodySmall,
                    color = NxColor.lead(),
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionLabel(s.text("aboutSectionThanks"))
        Spacer(Modifier.height(10.dp))
        TESTERS.forEach { login -> Tester(login, s.text("aboutRoleTester")) }
        Spacer(Modifier.height(8.dp))
        NxText(
            text  = s.text("aboutThanksUsers"),
            style = NxType.bodyMedium,
            color = NxInk.quiet,
        )

        Spacer(Modifier.height(20.dp))
        SectionLabel(s.text("aboutSectionTechnologies"))
        Spacer(Modifier.height(8.dp))

        val techs = listOf(
            "Kotlin ${BuildConfig.KOTLIN_VERSION}"   to s.text("techKotlinDesc"),
            "Compose ${BuildConfig.COMPOSE_VERSION}" to s.text("techComposeDesc"),
            "Ktor ${BuildConfig.KTOR_VERSION}"       to s.text("techKtorDesc"),
            "Coil ${BuildConfig.COIL_VERSION}"       to s.text("techCoilDesc"),
            "Skia (Skiko) ${BuildConfig.SKIKO_VERSION}" to s.text("techSkiaDesc"),
        )

        techs.forEach { (name, desc) ->
            Row(Modifier.padding(vertical = 3.dp)) {
                NxText("•", color = NxColor.lead(), fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                NxText(
                    text       = name,
                    fontWeight = FontWeight.Medium,
                    color      = NxInk.main,
                    style      = NxType.bodyMedium,
                )
                Spacer(Modifier.width(6.dp))
                NxText(
                    text     = "— $desc",
                    color    = NxInk.quiet,
                    style    = NxType.bodyMedium,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionLabel(s.text("aboutSectionLicense"))
        Spacer(Modifier.height(8.dp))

        NxText(
            text  = s.text("aboutLicenseText"),
            style = NxType.bodySmall,
            color = NxInk.quiet,
        )
    }
}

/** Who tested the launcher, by their GitHub login, which is also where their picture and their page are. */
private val TESTERS = listOf("ChoKO-pAYY", "d4cwxh-tech")

/**
 * One tester: their picture, their login and what they did, opening their page on a press. The kit's row, so the
 * highlight under the pointer is the one every pressable row has: soft, in the look's shape, eased by its motion.
 */
@Composable
private fun Tester(login: String, role: String) {
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    NxRow(
        title    = login,
        subtitle = role,
        onClick  = openUrl?.let { open -> { open("https://github.com/$login") } },
        leading  = {
            AsyncImage(
                model              = "https://github.com/$login.png?size=128",
                contentDescription = login,
                modifier           = Modifier.size(34.dp).clip(CircleShape),
                contentScale       = ContentScale.Crop,
                filterQuality      = FilterQuality.High,
            )
        },
    ) {
        Symbol(NxIcon.OpenInNew, null, tint = NxInk.quiet.copy(alpha = 0.4f), modifier = Modifier.size(14.dp))
    }
}
