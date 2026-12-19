package dev.hivens.about.page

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
import dev.hivens.ui.nx.NxRow
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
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
    val s = strings(AboutPageModule.ID)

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
                model              = "https://github.com/$CREATOR_LOGIN.png?size=256",
                contentDescription = CREATOR_NAME,
                modifier           = Modifier.size(46.dp).clip(CircleShape),
                contentScale       = ContentScale.Crop,
                filterQuality      = FilterQuality.High,
            )
            Spacer(Modifier.width(12.dp))
            Column {
                NxText(
                    text       = CREATOR_NAME,
                    fontWeight = FontWeight.Bold,
                    color      = NxInk.main,
                )
                NxText(
                    text  = s.text("aboutRoleCreator"),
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
        // The thanks to the player, written by hand in the motto's face: a line, and its reason set in under it.
        val hand = scriptFace(s.locale.language)
        NxText(
            text       = s.text("aboutThanksUsersLead"),
            style      = NxType.titleMedium,
            fontFamily = hand,
            color      = NxColor.lead(),
        )
        NxText(
            text       = s.text("aboutThanksUsersWhy"),
            style      = NxType.titleMedium,
            fontFamily = hand,
            color      = NxInk.main,
            modifier   = Modifier.padding(start = 28.dp),
        )

        Spacer(Modifier.height(20.dp))
        SectionLabel(s.text("aboutSectionTechnologies"))
        Spacer(Modifier.height(8.dp))

        builtWith(s).forEach { (name, desc) ->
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

/** Who made the launcher, as the page names them, and the GitHub login their picture is under. */
internal const val CREATOR_NAME: String = "Haru (Hivens)"
internal const val CREATOR_LOGIN: String = "Kitty-Hivens"

/**
 * Who the copyright line names: the name the launcher is published under, the one of the domain and the packages, rather
 * than the GitHub account the creator signs with.
 */
internal const val COPYRIGHT_HOLDER: String = "Hivens"

/** The creator's name as they sign it under the colophon: their GitHub login, as the testers sign theirs. */
internal const val CREATOR_SIGNATURE: String = CREATOR_LOGIN

/** Who tested the launcher, by their GitHub login, which is also where their picture and their page are. */
internal val TESTERS: List<String> = listOf("ChoKO-pAYY", "d4cwxh-tech")

/** The libraries the launcher is built on, each with its version and what it does here. */
internal fun builtWith(s: Strings): List<Pair<String, String>> = listOf(
    "Kotlin ${BuiltWith.KOTLIN_VERSION}" to s.text("techKotlinDesc"),
    "Compose ${BuiltWith.COMPOSE_VERSION}" to s.text("techComposeDesc"),
    "Ktor ${BuiltWith.KTOR_VERSION}" to s.text("techKtorDesc"),
    "Coil ${BuiltWith.COIL_VERSION}" to s.text("techCoilDesc"),
    "Skia (Skiko) ${BuiltWith.SKIKO_VERSION}" to s.text("techSkiaDesc"),
)

/** One tester: their picture, their login and what they did. A credit to read, not a link. */
@Composable
internal fun Tester(login: String, role: String) {
    NxRow(
        title    = login,
        subtitle = role,
        leading  = {
            AsyncImage(
                model              = "https://github.com/$login.png?size=128",
                contentDescription = login,
                modifier           = Modifier.size(34.dp).clip(CircleShape),
                contentScale       = ContentScale.Crop,
                filterQuality      = FilterQuality.High,
            )
        },
    )
}
