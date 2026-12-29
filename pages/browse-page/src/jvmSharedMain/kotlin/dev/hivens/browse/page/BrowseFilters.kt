package dev.hivens.browse.page

import androidx.compose.animation.core.MutableTransitionState
import dev.hivens.catalogue.api.CatalogueTags
import dev.hivens.catalogue.kit.RESOLUTIONS_HEADER
import dev.hivens.catalogue.api.Disclosure
import dev.hivens.catalogue.api.ENV_CLIENT
import dev.hivens.catalogue.api.ENV_SERVER
import dev.hivens.catalogue.api.FilterField
import dev.hivens.catalogue.api.GameVersionTag
import dev.hivens.catalogue.api.ProjectTypes
import dev.hivens.catalogue.api.SearchFilter
import dev.hivens.catalogue.api.groupGameVersions
import dev.hivens.i18n.api.Strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.pack.ui.kit.LoaderNames
import dev.hivens.catalogue.kit.categoryLabel
import dev.hivens.catalogue.kit.gameVersionLabel

internal const val MODPACK = ProjectTypes.MODPACK

/**
 * One block of the filter rail, after the catalogue's own sidebar: what it narrows,
 * which project types have it, and how its choices are read.
 *
 * Categories are four groups and not one, because the catalogue files them under
 * four headers and a resource pack's resolution is a different question from its
 * style.
 */
internal enum class FilterGroup(
    val field: FilterField,
    /** The catalogue's header for a category group, null for the rest. */
    val header: String? = null,
    /** Whether a choice can also be ruled out. */
    val excludes: Boolean = true,
) {
    GameVersion(FilterField.GameVersion, excludes = false),
    Loader(FilterField.Loader),
    Categories(FilterField.Category, header = "categories"),
    Features(FilterField.Category, header = "features"),
    Resolutions(FilterField.Resolution, header = RESOLUTIONS_HEADER),
    Performance(FilterField.Category, header = "performance impact"),
    Environment(FilterField.Environment, excludes = false),
    License(FilterField.OpenSource),
    Exclusions(FilterField.Disclosure),
}

internal fun FilterGroup.title(s: Strings): String = when (this) {
    FilterGroup.GameVersion -> s.text("browseFilterVersion")
    FilterGroup.Loader -> s.text("browseFilterLoader")
    FilterGroup.Categories -> s.text("browseFilterCategories")
    FilterGroup.Features -> s.text("browseFilterFeatures")
    FilterGroup.Resolutions -> s.text("browseFilterResolutions")
    FilterGroup.Performance -> s.text("browseFilterPerformance")
    FilterGroup.Environment -> s.text("browseFilterEnvironment")
    FilterGroup.License -> s.text("browseFilterLicense")
    FilterGroup.Exclusions -> s.text("browseFilterExclusions")
}

/** How a choice is marked beside its name. */
internal sealed interface ChoiceMark {
    data class Glyph(val icon: IconKey) : ChoiceMark

    /** A loader's own logo, see [dev.hivens.content.kit.LoaderGlyph]. */
    data class Loader(val name: String) : ChoiceMark

    /** The catalogue's own SVG, drawn in the row's ink. */
    data class Svg(val source: String) : ChoiceMark
}

/**
 * One choice in a group. [filter] is it asked for; ruling it out is the same value
 * excluded. [secondary] choices are folded behind "show more", the way the catalogue
 * shows the three loaders most packs run and keeps the rest a click away.
 */
internal class FilterChoice(
    val filter: SearchFilter,
    val label: String,
    val mark: ChoiceMark? = null,
    val secondary: Boolean = false,
)

/**
 * The choices [group] offers for [type], from the catalogue's lists. Empty where the
 * group does not apply to the type or the lists are not read yet, which is what
 * keeps a block off the rail. A category is named in [categories], the catalogue
 * kit's words, and a loader in [loaders].
 */
internal fun choicesFor(
    group: FilterGroup,
    type: String,
    tags: CatalogueTags?,
    s: Strings,
    categories: Strings,
    loaders: LoaderNames,
    allVersions: Boolean = false,
): List<FilterChoice> = when (group) {
    FilterGroup.GameVersion -> tags?.gameVersions.orEmpty()
        .filter { allVersions || it.versionType == GameVersionTag.RELEASE }
        .map { FilterChoice(SearchFilter(FilterField.GameVersion, it.version), it.version) }
    FilterGroup.Loader -> {
        // Of the loaders of mods, the first a person is offered anywhere.
        val defaults = if (type == ProjectTypes.MOD) loaders.ids.take(LOADERS_AT_FIRST) else DEFAULT_LOADERS[type].orEmpty()
        tags?.loaders.orEmpty()
            .filter { loader -> loaderFits(type, loader.supportedProjectTypes) }
            .map { loader ->
                FilterChoice(
                    SearchFilter(FilterField.Loader, loader.name),
                    loaders[loader.name],
                    ChoiceMark.Loader(loader.name),
                    secondary = defaults.isNotEmpty() && loader.name !in defaults,
                )
            }
            .sortedBy { it.secondary }
    }
    FilterGroup.Categories, FilterGroup.Features, FilterGroup.Resolutions, FilterGroup.Performance ->
        tags?.categories.orEmpty()
            .filter { it.projectType == type && it.header == group.header }
            .map { tag ->
                FilterChoice(
                    SearchFilter(group.field, tag.name),
                    categories.categoryLabel(tag.name),
                    tag.icon.takeIf { it.isNotBlank() }?.let { ChoiceMark.Svg(it) },
                )
            }
            .let { choices -> if (group == FilterGroup.Resolutions) choices.sortedBy { resolutionOrder(it.filter.value) } else choices.sortedBy { it.label } }
    FilterGroup.Environment -> if (type == ProjectTypes.MOD || type == MODPACK) {
        listOf(
            FilterChoice(SearchFilter(FilterField.Environment, ENV_CLIENT), s.text("browseFilterClient"), ChoiceMark.Glyph(NxIcon.Computer)),
            FilterChoice(SearchFilter(FilterField.Environment, ENV_SERVER), s.text("browseFilterServer"), ChoiceMark.Glyph(NxIcon.Storage)),
        )
    } else {
        emptyList()
    }
    FilterGroup.License -> listOf(
        FilterChoice(SearchFilter(FilterField.OpenSource, OPEN_SOURCE), s.text("browseFilterOpenSource"), ChoiceMark.Glyph(NxIcon.Code)),
    )
    FilterGroup.Exclusions -> DISCLOSURES
        .filter { (kind, _) -> kind !in MODS_AND_MODPACKS_ONLY || type == ProjectTypes.MOD || type == MODPACK }
        .map { (kind, icon) -> FilterChoice(SearchFilter(FilterField.Disclosure, kind, excluded = true), disclosureLabel(kind, s), ChoiceMark.Glyph(icon)) }
}

/** The value a licence choice carries. The field is a boolean and the value is ignored. */
internal const val OPEN_SOURCE = "open_source"

/**
 * Which loaders a type is filtered by: those it publishes for, without the server
 * platforms and data packs, which share the mod type in the catalogue's list but
 * are not what a mod search means.
 *
 * None for a resource pack. Its only loader is `minecraft`, and the catalogue keeps
 * loaders and resolutions in one index field, so the two chosen together were sent
 * as one either-of: picking Minecraft beside `16x` matched every resource pack and
 * the resolution narrowed nothing.
 */
private fun loaderFits(type: String, supported: List<String>): Boolean = when (type) {
    "mod" -> "mod" in supported && "plugin" !in supported && "datapack" !in supported
    "resourcepack" -> false
    else -> type in supported
}

/** How many loaders of mods are shown before "show more". */
private const val LOADERS_AT_FIRST = 3

/** What a shader runs on that is shown before "show more", the catalogue's own defaults. No module brings one of these. */
private val DEFAULT_LOADERS = mapOf(
    "shader" to listOf("iris", "optifine", "vanilla"),
)

/** Resolutions read smallest first, which is not how they sort as text. */
private fun resolutionOrder(value: String): Int = value.takeWhile { it.isDigit() }.toIntOrNull() ?: 0

/**
 * What can be ruled out by its author's own declaration, in the order a reader
 * scans for it. Telemetry and system interactions are declared for mods and
 * modpacks only, so the other kinds do not offer them.
 */
private val DISCLOSURES = listOf(
    Disclosure.TELEMETRY to NxIcon.Wifi,
    Disclosure.ADVERTISEMENTS to NxIcon.Campaign,
    Disclosure.PAID_FEATURES to NxIcon.Paid,
    Disclosure.AI_CONTENT to NxIcon.Science,
    Disclosure.AI_FUNCTIONALITY to NxIcon.Science,
    Disclosure.SYSTEM_INTERACTIONS to NxIcon.Computer,
    Disclosure.EPILEPSY_TRIGGERS to NxIcon.Visibility,
    ARCHIVED to NxIcon.Inventory2,
)

private const val ARCHIVED = "archived"

private val MODS_AND_MODPACKS_ONLY = setOf(Disclosure.TELEMETRY, Disclosure.SYSTEM_INTERACTIONS)

private fun disclosureLabel(kind: String, s: Strings): String = when (kind) {
    Disclosure.TELEMETRY -> s.text("modDisclosureTelemetry")
    Disclosure.ADVERTISEMENTS -> s.text("modDisclosureAds")
    Disclosure.PAID_FEATURES -> s.text("modDisclosurePaid")
    Disclosure.AI_CONTENT -> s.text("modDisclosureAiContent")
    Disclosure.AI_FUNCTIONALITY -> s.text("modDisclosureAiFunctionality")
    Disclosure.SYSTEM_INTERACTIONS -> s.text("modDisclosureSystem")
    Disclosure.EPILEPSY_TRIGGERS -> s.text("modDisclosureEpilepsy")
    else -> s.text("browseFilterArchived")
}

/** The name a chosen filter is shown by in a chip, when the group's choices are not at hand. A category is named in [categories]. */
internal fun filterLabel(filter: SearchFilter, s: Strings, categories: Strings, loaders: LoaderNames): String = when (filter.field) {
    FilterField.GameVersion -> filter.value
    FilterField.Loader -> loaders[filter.value]
    FilterField.Category, FilterField.Resolution -> categories.categoryLabel(filter.value)
    FilterField.Environment -> if (filter.value == ENV_CLIENT) s.text("browseFilterClient") else s.text("browseFilterServer")
    FilterField.OpenSource -> s.text("browseFilterOpenSource")
    FilterField.Disclosure -> disclosureLabel(filter.value, s)
    FilterField.Project -> filter.value
}

/** One chip under the search, standing for one chosen filter or several. */
internal class ChosenChip(val label: String, val filters: List<SearchFilter>, val excluded: Boolean = false)

/**
 * The chosen filters as chips, game versions folded.
 *
 * Every chosen version as its own chip ran to seven for one minor line, which is
 * what a tag like `1.20.x` asks for. Versions fold the way a project's page folds
 * them: a whole major is `1.20.x`, a run inside one is `1.20.2-1.20.4`, and a chip
 * takes all of its versions off at once. A version the fold has no place for, a
 * snapshot beside releases, keeps a chip of its own, so every choice stays
 * removable. Without the catalogue's list nothing is folded.
 */
internal fun chosenChips(chosen: Collection<SearchFilter>, versions: List<GameVersionTag>, s: Strings, categories: Strings, loaders: LoaderNames): List<ChosenChip> {
    val sorted = chosen.sortedWith(compareBy({ it.field.ordinal }, { it.value }))
    val (picked, rest) = sorted.partition { it.field == FilterField.GameVersion && !it.excluded }
    val groups = groupGameVersions(picked.map { it.value }, versions)
    val folded = groups.map { g -> ChosenChip(categories.gameVersionLabel(g), g.versions.map { SearchFilter(FilterField.GameVersion, it) }) }
    val covered = groups.flatMapTo(HashSet()) { it.versions }
    val loose = picked.filter { it.value !in covered }.map { ChosenChip(it.value, listOf(it)) }
    return folded + loose + rest.map { ChosenChip(filterLabel(it, s, categories, loaders), listOf(it), it.excluded) }
}

/** A chip in the row, and whether it is there, coming or leaving. */
internal class ShownChip(val chip: ChosenChip, val seen: MutableTransitionState<Boolean>) {
    val id: Any = chip.filters.first().field to chip.label

    val hasLeft: Boolean get() = seen.isIdle && !seen.currentState
}

/** The chips of a row on screen. One taken off keeps its place until it has left. */
internal class ChipRow {
    private var shown: List<ShownChip>? = null

    /** What to draw for [chips]. Those of the first call stand there, since the row opens with them. */
    fun showing(chips: List<ChosenChip>): List<ShownChip> {
        val before = shown.orEmpty()
        val now = chips.mapTo(ArrayList()) { chip ->
            val new = ShownChip(chip, MutableTransitionState(shown == null))
            val seen = before.firstOrNull { it.id == new.id }?.seen ?: new.seen
            seen.targetState = true
            ShownChip(chip, seen)
        }
        before.forEachIndexed { i, old ->
            if (old.hasLeft || now.any { it.id == old.id }) return@forEachIndexed
            old.seen.targetState = false
            val neighbour = before.take(i).lastOrNull { b -> now.any { it.id == b.id } }
            now.add(now.indexOfFirst { it.id == neighbour?.id } + 1, old)
        }
        shown = now
        return now
    }
}
