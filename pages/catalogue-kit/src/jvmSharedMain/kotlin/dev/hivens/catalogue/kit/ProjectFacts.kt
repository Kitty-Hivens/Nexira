package dev.hivens.catalogue.kit

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.hivens.catalogue.api.Disclosure
import dev.hivens.catalogue.api.ProjectLink
import dev.hivens.catalogue.api.ProjectLinkKind
import dev.hivens.i18n.api.Strings
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/**
 * The rules that turn what a catalogue stores into what a reader reads.
 *
 * Kept out of the composables on purpose. Every one of them was worked out
 * against real payloads in the mock-up and every one is a judgement that can be
 * wrong in a way a screenshot shows and a type does not: fifty-eight game
 * versions folded into four chips, a loader's own capitalisation, two
 * independent side flags read as one phrase. Pure functions over [Strings], so
 * the judgement is testable without a composition and says the same thing in
 * four languages.
 */

/**
 * The colour of [loader], for a chip whose loader has no mark to draw: its own where a module brought it. Iris and
 * OptiFine are listed among the loaders and brought by nobody, so theirs are here, by eye.
 */
@Composable
fun loaderDot(loader: String): Color {
    val id = loader.lowercase()
    val brought = rememberScopedSource(LaunchKeys.Loaders).valueOrNull().orEmpty().firstOrNull { it.loader == id }
    return brought?.look?.let { Color(it.color) } ?: when (id) {
        "iris" -> Color(0xFF6BC1E8)
        "optifine" -> Color(0xFFC0392B)
        else -> Color(0xFF8A8A96)
    }
}

/** One place a project runs, as its own chip. */
enum class Environment { Client, Server, Both }

/**
 * Where a project runs, as chips rather than as one sentence.
 *
 * The first pass here collapsed the two side flags into a single phrase, which
 * loses the case the fields exist for: a mod that is required on the client and
 * optional on the server is BOTH "client-side" and "works on a server", and one
 * word has to pick. The catalogue's own page emits one chip per true statement and
 * so does this.
 *
 * Empty where neither side was answered, which is a file nobody asked, not a file
 * that runs nowhere.
 */
fun environments(client: String?, server: String?): List<Environment> {
    if (client == null || server == null) return emptyList()
    if (client == UNKNOWN && server == UNKNOWN) return emptyList()
    if (client == UNSUPPORTED && server == UNSUPPORTED) return emptyList()

    val out = mutableListOf<Environment>()
    if ((client == REQUIRED && server != REQUIRED) || (client == OPTIONAL && server == OPTIONAL)) {
        out += Environment.Client
    }
    if ((server == REQUIRED && client != REQUIRED) || (client == OPTIONAL && server == OPTIONAL)) {
        out += Environment.Server
    }
    if (client != UNSUPPORTED && server != UNSUPPORTED && client != UNKNOWN && server != UNKNOWN) {
        out += Environment.Both
    }
    return out
}

fun environmentLabel(environment: Environment, s: Strings): String = when (environment) {
    Environment.Client -> s.text("modEnvClientOnly")
    Environment.Server -> s.text("modEnvServerOnly")
    Environment.Both -> s.text("modEnvBoth")
}

private const val REQUIRED = "required"
private const val OPTIONAL = "optional"
private const val UNSUPPORTED = "unsupported"
private const val UNKNOWN = "unknown"

/** Short, human, and never the raw LicenseRef machinery. */
fun licenseLabel(id: String?, name: String?, s: Strings): String {
    val chosen = id?.takeIf { it.isNotBlank() } ?: return name?.takeIf { it.isNotBlank() } ?: s.text("modLicenseUnknown")
    return when {
        chosen == "LicenseRef-All-Rights-Reserved" -> s.text("modLicenseAllRights")
        chosen.startsWith("LicenseRef-") -> chosen.removePrefix("LicenseRef-").replace('-', ' ')
        else -> chosen
    }
}

/**
 * A download count a 300dp column can hold.
 *
 * The decimal is formatted here and the unit comes from the locale, because
 * "1.2 M" and "1,2 Mio." differ in both halves and only one of them is a number.
 */
fun compactCount(n: Long, s: Strings): String = when {
    n >= 1_000_000 -> s.text("compactMillions", "%.1f".format(n / 1_000_000.0))
    n >= 1_000 -> s.text("compactThousands", "%.1f".format(n / 1_000.0))
    else -> n.toString()
}

/**
 * One declaration as a headline and the author's own lines under it.
 *
 * The consent mode is the whole of what a reader wants from a telemetry entry, so
 * it never collapses into the bare word. A type this build has never heard of
 * comes through as itself: the vocabulary is the server's and it grows, and
 * hiding the newest thing an author can disclose is the one failure this block
 * exists to prevent.
 */
fun disclosureLine(d: Disclosure, s: Strings): Pair<String, List<String>> = when (d.type) {
    Disclosure.TELEMETRY -> when (d.consent) {
        "opt_in" -> s.text("modDisclosureTelemetryOptIn")
        "opt_out" -> s.text("modDisclosureTelemetryOptOut")
        "always_active" -> s.text("modDisclosureTelemetryAlways")
        else -> s.text("modDisclosureTelemetry")
    } to d.dataCollected
    Disclosure.ADVERTISEMENTS -> s.text("modDisclosureAds") to listOfNotNull(d.note)
    Disclosure.PAID_FEATURES -> s.text("modDisclosurePaid") to d.features
    Disclosure.AI_CONTENT -> s.text("modDisclosureAiContent") to listOfNotNull(d.note)
    Disclosure.AI_FUNCTIONALITY -> s.text("modDisclosureAiFunctionality") to listOfNotNull(d.note)
    Disclosure.SYSTEM_INTERACTIONS -> s.text("modDisclosureSystem") to listOfNotNull(d.note)
    Disclosure.EPILEPSY_TRIGGERS -> s.text("modDisclosureEpilepsy") to listOfNotNull(d.note)
    Disclosure.DERIVATIVE_WORK ->
        d.type to (listOfNotNull(d.note) + d.sources.map { it.label }.filter { it.isNotBlank() })
    else -> d.type to listOfNotNull(d.note)
}

/** The one declaration that can hurt a reader rather than inform them. */
fun disclosureIsWarning(d: Disclosure): Boolean =
    d.type == Disclosure.EPILEPSY_TRIGGERS

/**
 * The order declarations are read in, which is not the order they arrive in.
 *
 * The API returns them however the author edited them, so the same two projects
 * put "contains advertising" in different places and a reader scanning a column
 * has to read all of it every time. The one that can physically hurt someone goes
 * first; the rest run from what the project IS down to what it does behind you.
 * Anything this build has never heard of keeps its place at the end rather than
 * being dropped.
 */
fun disclosuresInReadingOrder(disclosures: List<Disclosure>): List<Disclosure> =
    disclosures.sortedBy { d ->
        DISCLOSURE_ORDER.indexOf(d.type).takeIf { it >= 0 } ?: DISCLOSURE_ORDER.size
    }

private val DISCLOSURE_ORDER = listOf(
    Disclosure.EPILEPSY_TRIGGERS,
    Disclosure.AI_CONTENT,
    Disclosure.AI_FUNCTIONALITY,
    Disclosure.ADVERTISEMENTS,
    Disclosure.PAID_FEATURES,
    Disclosure.TELEMETRY,
    Disclosure.SYSTEM_INTERACTIONS,
    Disclosure.DERIVATIVE_WORK,
)

/**
 * What one of the author's addresses is called.
 *
 * The destination's own name wins where it has one, which is how a row of
 * donation links stops being five identical lines.
 */
fun linkLabel(link: ProjectLink, s: Strings): String =
    link.label ?: linkLabel(link.kind, s)

private fun linkLabel(kind: ProjectLinkKind, s: Strings): String = when (kind) {
    ProjectLinkKind.Issues -> s.text("modLinkIssues")
    ProjectLinkKind.Source -> s.text("modLinkSource")
    ProjectLinkKind.Wiki -> s.text("modLinkWiki")
    ProjectLinkKind.Discord -> s.text("modLinkDiscord")
    ProjectLinkKind.Donate -> s.text("modLinkDonate")
    ProjectLinkKind.Page -> s.text("modLinkPage")
}
