package dev.hivens.about.page

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.hivens.app.information.api.AppInformation
import dev.hivens.about.page.generated.resources.Res
import dev.hivens.about.page.generated.resources.feather
import dev.hivens.about.page.generated.resources.marck_script
import dev.hivens.about.page.generated.resources.yuji_syuku_motto
import org.jetbrains.compose.resources.Font
import dev.hivens.i18n.api.strings
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.painterResource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor

// Logo + title + version + build-date + description card.
@Serializable
data class AboutLogoProps(
    @PropLabel("widget.about.logo.title") val title: String = "",
    // The version is already shown in the Updates card, so it is hidden here by
    // default; build date and tagline stay on but are toggleable.
    @PropLabel("widget.about.logo.showVersion") val showVersion: Boolean = false,
    @PropLabel("widget.about.logo.showBuildDate") val showBuildDate: Boolean = true,
    @PropLabel("widget.about.logo.showTagline") val showTagline: Boolean = true,
)

@Widget(
    id = "about.logo",
    displayName = "widget.about.logo",
    propsClass = AboutLogoProps::class,
)
@Composable
fun AboutLogoWidget(instance: WidgetInstance) = NxSurface(SurfaceKind.Card, borderWidthDp = 1f) {
    AboutLogoWidgetBody(instance)
}

@Composable
private fun AboutLogoWidgetBody(instance: WidgetInstance) {
    val p = instance.rememberProps<AboutLogoProps>()
    val s = strings(AboutPageModule.ID)

    Column(
        modifier            = Modifier.fillMaxWidth().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The feather in the theme's lead colour, so it follows a change of theme the way the rest of the page does.
        Image(
            painter            = painterResource(Res.drawable.feather),
            contentDescription = s.text("aboutLogoDesc"),
            modifier           = Modifier.size(86.dp),
            colorFilter        = ColorFilter.tint(NxColor.lead()),
        )
        Spacer(Modifier.height(16.dp))

        NxText(
            text       = p.title.ifBlank { AppInformation.found.name },
            style      = NxType.headlineMedium,
            fontWeight = FontWeight.Black,
            color      = NxInk.main,
        )
        if (p.showVersion) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .clip(NxShapes.tooltip)
                    .background(NxColor.lead().copy(alpha = 0.15f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                NxText(
                    text       = "v${AppInformation.found.version.removePrefix("v")}",
                    style      = NxType.labelLarge,
                    color      = NxColor.lead(),
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (p.showBuildDate) {
            val buildDate = remember(s.locale) { buildDate(s.locale) }
            Spacer(Modifier.height(8.dp))
            NxText(
                text  = s.text("aboutBuildDate", buildDate),
                style = NxType.bodySmall,
                color = NxInk.quiet.copy(alpha = 0.6f),
            )
        }

        if (p.showTagline) {
            Spacer(Modifier.height(16.dp))
            // The motto, written as if by the feather above it: a script face in the lead colour. Japanese is set in a
            // brush face of its own, since a Latin and Cyrillic script has no kana. See [scriptFace].
            NxText(
                text       = s.text("aboutDescription"),
                style      = NxType.headlineSmall,
                fontFamily = scriptFace(s.locale.language),
                color      = NxColor.lead(),
                textAlign  = TextAlign.Center,
            )
        }
    }
}

/**
 * The face the About page writes by hand in: the motto and the thanks to the player. Yuji Syuku for Japanese, Marck
 * Script for every other language. Both are OFL, with their licences beside them in `files/`.
 *
 * Marck Script is shipped whole, since its licence reserves its name for an unchanged copy. Yuji Syuku is eight
 * megabytes whole and carries only the characters of those Japanese lines here, cut with fontTools:
 * `subset.Subsetter` over `YujiSyuku-Regular.ttf` populated with `aboutDescription`, `aboutThanksUsersLead` and
 * `aboutThanksUsersWhy` of `ja.properties`, every layout feature and name kept. A change to any of them needs that cut
 * again, and ScriptFaceTest fails until it is made.
 */
@Composable
internal fun scriptFace(language: String): FontFamily =
    FontFamily(Font(if (language == "ja") Res.font.yuji_syuku_motto else Res.font.marck_script))

/** The face a signature is written in: Marck Script in every language, since a name is written in its own letters. */
@Composable
internal fun signatureFace(): FontFamily = FontFamily(Font(Res.font.marck_script))

/**
 * When the commit this build was made from was made, in the launcher's language, or a dash where the build stamped none.
 * The launcher's language and not the system's, so a Russian launcher on an English system names a Russian month.
 */
internal fun buildDate(locale: Locale): String =
    AppInformation.found.committedAt?.let { SimpleDateFormat("dd MMM yyyy, HH:mm", locale).format(Date(it)) } ?: "--"
