package dev.hivens.ui.layout

import dev.hivens.pack.versions.page.api.PackVersionsPageApi
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.page.card.PackPageCardModule
import dev.hivens.console.page.ConsolePageModule
import dev.hivens.activity.api.ActivityApi
import dev.hivens.activity.nx.ActivityNxModule
import dev.hivens.accounts.nx.AccountsNxModule
import dev.hivens.notices.nx.NoticesNxModule
import dev.hivens.layout.containers.LayoutContainersModule
import dev.hivens.input.bindings.InputBindingsModule
import dev.hivens.decor.DecorModule
import dev.hivens.sessions.strip.SessionsStripModule
import dev.hivens.media.api.MediaApi
import dev.hivens.loader.cleanroom.CleanroomModule
import dev.hivens.loader.fabric.FabricModule
import dev.hivens.loader.forge.ForgeModule
import dev.hivens.loader.liteloader.LiteLoaderModule
import dev.hivens.loader.lwjgl3ify.Lwjgl3ifyModule
import dev.hivens.library.page.LibraryPageModule
import dev.hivens.home.page.api.HomePageApi
import dev.hivens.browse.page.api.BrowsePageApi
import dev.hivens.catalogue.pack.page.api.CataloguePackPageApi
import dev.hivens.project.page.api.ProjectPageApi
import dev.hivens.projectbuild.page.api.ProjectBuildPageApi
import dev.hivens.theme.picker.page.api.ThemePickerPageApi
import dev.hivens.files.AtomicFiles
import dev.hivens.files.readUtf8
import dev.hivens.editor.EditorModule
import dev.hivens.update.api.UpdateApi
import dev.hivens.boot.screen.BootScreenModule
import dev.hivens.recovery.RecoveryModule
import dev.hivens.system.info.SystemInfoModule
import dev.hivens.sessions.api.SessionsApi
import dev.hivens.console.api.ConsoleApi
import dev.hivens.diagnostics.api.DiagnosticsApi
import dev.hivens.backgrounds.BackgroundsModule
import dev.hivens.players.PlayersModule
import dev.hivens.news.curated.CuratedModule
import dev.hivens.news.minecraft.MinecraftNewsModule
import dev.hivens.news.packs.PacksNewsModule
import dev.hivens.news.feed.NewsFeedModule
import dev.hivens.news.syndication.SyndicationModule
import dev.hivens.smartycraft.api.SmartyCraftApi
import dev.hivens.about.page.api.AboutPageApi
import dev.hivens.settings.page.api.SettingsPageApi
import dev.hivens.profile.page.api.ProfilePageApi
import dev.hivens.wardrobe.page.api.WardrobePageApi
import dev.hivens.background.page.api.BackgroundPageApi
import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.SlotContent
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.flatMapWidgets
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.model.widgets
import dev.hivens.worlds.nx.WorldsNxModule
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

private val log = LoggerFactory.getLogger("dev.hivens.ui.layout.EditorCarriedIn")

/**
 * Puts the editor into the person's own document once, the way the standard document has it: the editor's module
 * among the modules it names, and the editor's resident in its start composition, its record as the standard one
 * keeps it. A document saved before the editor was a module of its own and a resident names neither, and without the
 * editor there is no way to arrange it or go back to the standard one.
 *
 * A value step over what is there, done once for the data directory and recorded in [steps]: a person who takes the
 * editor out of their document afterwards keeps it out. Nothing is done to a document the launcher does not write,
 * and the step waits for a start where it does. The standard document has the editor already, so where the person
 * keeps none of their own the step is recorded and nothing changed.
 */
internal fun carryEditorIn(document: InterfaceDocument, steps: Path) =
    takeStep(document, steps, EDITOR_STEP) { withEditor(it, document.standard) }

/**
 * Puts each module that became one of its own after the person's document was saved into it once, among the modules it
 * names: every module the standard document names that a document saved before the module existed neither names nor gets
 * through what another named module requires. A document saved before one of them was a module names none, and without
 * it the launcher would lose what the module now does, a page its screen or its values and a placed widget its words.
 * Done and recorded the way [carryEditorIn] is, one step a module, so a person who takes one out afterwards keeps it out.
 */
internal fun carryModulesIn(document: InterfaceDocument, steps: Path) {
    ModuleSteps.forEach { (step, id) -> takeStep(document, steps, step) { withModule(it, id) } }
}

/** The modules [carryModulesIn] puts in, each by the name of its step. */
internal val ModuleSteps: List<Pair<String, String>> = listOf(
    "update" to UpdateApi.ID,
    "boot-screen" to BootScreenModule.ID,
    "recovery" to RecoveryModule.ID,
    "system-info" to SystemInfoModule.ID,
    "sessions" to SessionsApi.ID,
    "diagnostics" to DiagnosticsApi.ID,
    "console" to ConsoleApi.ID,
    "backgrounds" to BackgroundsModule.ID,
    "about-page" to AboutPageApi.ID,
    "background-page" to BackgroundPageApi.ID,
    "wardrobe-page" to WardrobePageApi.ID,
    "profile-page" to ProfilePageApi.ID,
    "settings-page" to SettingsPageApi.ID,
    "theme-picker-page" to ThemePickerPageApi.ID,
    "library-page" to LibraryPageModule.ID,
    "pack-versions-page" to PackVersionsPageApi.ID,
    "home-page" to HomePageApi.ID,
    "players" to PlayersModule.ID,
    "news-feed" to NewsFeedModule.ID,
    "news-smartycraft" to SmartyCraftApi.ID,
    "news-curated" to CuratedModule.ID,
    "news-minecraft" to MinecraftNewsModule.ID,
    "news-packs" to PacksNewsModule.ID,
    "news-syndication" to SyndicationModule.ID,
    "browse-page" to BrowsePageApi.ID,
    "catalogue-pack-page" to CataloguePackPageApi.ID,
    "project-page" to ProjectPageApi.ID,
    "project-build-page" to ProjectBuildPageApi.ID,
    "pack-page" to PackPageApi.ID,
    "pack-page-card" to PackPageCardModule.ID,
    "console-page" to ConsolePageModule.ID,
    "notices-nx" to NoticesNxModule.ID,
    "activity" to ActivityApi.ID,
    "activity-nx" to ActivityNxModule.ID,
    "accounts-nx" to AccountsNxModule.ID,
    "worlds-nx" to WorldsNxModule.ID,
    "layout-containers" to LayoutContainersModule.ID,
    "input-bindings" to InputBindingsModule.ID,
    "decor" to DecorModule.ID,
    "sessions-strip" to SessionsStripModule.ID,
    "media" to MediaApi.ID,
    "loader-forge" to ForgeModule.ID,
    "loader-fabric" to FabricModule.ID,
    "loader-cleanroom" to CleanroomModule.ID,
    "loader-lwjgl3ify" to Lwjgl3ifyModule.ID,
    "loader-liteloader" to LiteLoaderModule.ID,
)

/**
 * Puts each resident a module brought after the person's document was saved into its start composition once, as the
 * standard document has it: the window's video, which the media module draws over everything. A document saved before
 * names none, and without it nothing could show a video over the window. Done and recorded the way [carryEditorIn] is,
 * one step a resident, so a person who takes one out afterwards keeps it out.
 */
internal fun carryResidentsIn(document: InterfaceDocument, steps: Path) {
    ResidentSteps.forEach { (step, kind) -> takeStep(document, steps, step) { withResident(it, document.standard, kind) } }
}

/** The residents [carryResidentsIn] puts in, each by the name of its step. */
internal val ResidentSteps: List<Pair<String, WidgetKind>> = listOf(
    "media-fullscreen" to WidgetKind("media.fullscreen"),
)

/**
 * Takes out of the person's own document once each widget the launcher stopped bringing for good. Nothing draws one any
 * more, and left in, the editor would show it as a widget of a module that is not there. Done and recorded the way
 * [carryEditorIn] is.
 */
internal fun carryRetiredOut(document: InterfaceDocument, steps: Path) {
    RetiredSteps.forEach { (step, kind) -> takeStep(document, steps, step) { without(it, kind) } }
}

/** The widgets [carryRetiredOut] takes out, each by the name of its step. */
internal val RetiredSteps: List<Pair<String, WidgetKind>> = listOf(
    "certificate-prompt-out" to WidgetKind("net.certificate.prompt"),
)

/** [document] with no widget of [kind] in any composition. */
internal fun without(document: Document, kind: WidgetKind): Document =
    document.compositions.keys.fold(document) { changed, name ->
        changed.flatMapWidgets(name) { widget -> if (widget.kind == kind) emptyList() else listOf(widget) }
    }

/**
 * Puts what the screen effects let a person adjust into the appearance page of the person's own document once, as the
 * standard document has it. The page drew those rows itself before it was a module of its own, and since then they are
 * a widget of the host's in the slot the page leaves for them, which a document saved before holds nothing in. Done and
 * recorded the way [carryEditorIn] is.
 */
internal fun carryEffectsIn(document: InterfaceDocument, steps: Path) =
    takeStep(document, steps, EFFECTS_STEP) { withEffects(it, document.standard) }

/** [document] with every appearance page that has nothing in its effects slot holding what [standard] holds there. */
internal fun withEffects(document: Document, standard: Document): Document {
    val held = standard.compositions.values.flatMap { it.widgets().toList() }.firstOrNull { it.kind == BACKGROUND_SCREEN }?.children?.get(EFFECTS_SLOT)
        ?: return document
    return document.compositions.keys.fold(document) { changed, name ->
        changed.flatMapWidgets(name) { widget ->
            listOf(if (widget.kind == BACKGROUND_SCREEN && EFFECTS_SLOT !in widget.children) widget.copy(children = widget.children + (EFFECTS_SLOT to held)) else widget)
        }
    }
}

/**
 * Puts the stage and its bands on the home of the person's own document once, where that home is still the one the launcher
 * shipped before it, a name and a list. A home somebody arranged is theirs and stays. Done and recorded the way
 * [carryEditorIn] is.
 */
internal fun carryStageIn(document: InterfaceDocument, steps: Path) =
    takeStep(document, steps, STAGE_STEP) { withStage(it, document.standard) }

/** [document] with every home that holds the widgets of [HomeBeforeTheStage], none of them adjusted, holding what [standard]'s holds. */
internal fun withStage(document: Document, standard: Document): Document {
    val held = standard.compositions.values.flatMap { it.widgets().toList() }.firstOrNull { it.kind == HOME_SCREEN }?.children?.get(HOME_SLOT) ?: return document
    return document.compositions.keys.fold(document) { changed, name ->
        changed.flatMapWidgets(name) { widget ->
            val home = widget.children[HOME_SLOT]?.widgets.orEmpty()
            val shipped = widget.kind == HOME_SCREEN && home.map { it.kind } == HomeBeforeTheStage && home.all { it.props.isEmpty() }
            listOf(if (shipped) widget.copy(children = widget.children + (HOME_SLOT to held)) else widget)
        }
    }
}

/**
 * Puts every pack there is on the home of the person's own document once, and takes out the page they were on with the
 * rail's way to it. Every home gets it, one somebody arranged too: there is no other list of the packs any more. Done and
 * recorded the way [carryEditorIn] is.
 */
internal fun carryLibraryIn(document: InterfaceDocument, steps: Path) =
    takeStep(document, steps, LIBRARY_STEP) { withLibraryAtHome(it, document.standard) }

/** Whether [document] was saved while the packs had a page of their own. */
internal fun namesLibraryPage(document: Document): Boolean =
    document.compositions.values.any { composition -> composition.widgets().any { it.kind in LibraryPageWidgets || it.leadsToLibrary() } }

/**
 * [document] without the library's page and the rail's entry for it, and with [standard]'s list of packs last on every
 * home that has none. A home that did not scroll scrolls as [standard]'s does, or the list is out of reach under the
 * rest. What stood on the page beside what drew it goes to the first home, before the packs.
 */
internal fun withLibraryAtHome(document: Document, standard: Document): Document {
    val shipped = standard.compositions.values.flatMap { it.widgets().toList() }.firstOrNull { it.kind == HOME_SCREEN }?.children?.get(HOME_SLOT) ?: return document
    val packs = shipped.widgets.firstOrNull { it.kind == LIBRARY_PACKS } ?: return document
    return document.compositions.entries.fold(document) { changed, (name, composition) ->
        var beside = composition.widgets().filter { it.kind == LIBRARY_SCREEN }.flatMap { it.children.values }.flatMap { it.widgets }
            .filter { it.kind !in LibraryPageWidgets }.toList()
        changed.flatMapWidgets(name) { widget ->
            when {
                widget.kind in LibraryPageWidgets || widget.leadsToLibrary() -> emptyList()
                widget.kind == HOME_SCREEN -> {
                    val held = widget.children[HOME_SLOT] ?: SlotContent()
                    val added = beside + if (held.widgets.any { it.kind == LIBRARY_PACKS }) emptyList() else listOf(packs)
                    beside = emptyList()
                    val home = if (added.isEmpty()) held else held.copy(widgets = held.widgets + added, viewport = held.viewport ?: shipped.viewport)
                    listOf(widget.copy(children = widget.children + (HOME_SLOT to home)))
                }
                else -> listOf(widget)
            }
        }
    }
}

/**
 * Puts the player's face with the card of accounts on the rail of the person's own document once, where the rail leads to
 * the profile page. The page stays, and is what the card gives way to in a narrow window. Done and recorded the way
 * [carryEditorIn] is.
 */
internal fun carryAccountsIn(document: InterfaceDocument, steps: Path) =
    takeStep(document, steps, ACCOUNTS_STEP) { withAccountsOnRail(it, document.standard) }

/** [document] with [standard]'s way to the accounts in the place of each way to the profile page. One that has it already is left as it is. */
internal fun withAccountsOnRail(document: Document, standard: Document): Document {
    val face = standard.compositions.values.flatMap { it.widgets().toList() }.firstOrNull { it.kind == ACCOUNTS_MENU } ?: return document
    return document.compositions.entries.fold(document) { changed, (name, composition) ->
        if (composition.widgets().any { it.kind == ACCOUNTS_MENU }) changed
        else changed.flatMapWidgets(name) { widget -> listOf(if (widget.leadsTo("Profile")) face.copy(placement = widget.placement) else widget) }
    }
}

private fun WidgetInstance.leadsToLibrary(): Boolean = leadsTo("Library")

private fun WidgetInstance.leadsTo(target: String): Boolean = kind == NAV_ENTRY && (props["target"] as? JsonPrimitive)?.contentOrNull == target

/** Changes the person's own document by [change] once, recorded in [steps] as [name]. */
private fun takeStep(document: InterfaceDocument, steps: Path, name: String, change: (Document) -> Document) {
    if (!document.writable) return
    val done = readDone(steps)
    if (name in done) return
    if (document.own.value) {
        val changed = change(document.document.value)
        if (changed != document.document.value && !document.update(change)) return
    }
    try {
        AtomicFiles.writeString(steps, Steps.json.encodeToString(Steps.serializer(), Steps(readDone(steps) + name)))
    } catch (e: Exception) {
        log.warn("Could not record the interface's step '{}', it is looked at again next start", name, e)
    }
}

/** [document] naming the module [id] among its modules. */
internal fun withModule(document: Document, id: String): Document =
    if (id in document.modules) document else document.copy(modules = document.modules + id)

/** [document] with the editor's module and, where its start composition has none, the editor's resident as [standard] has it. */
internal fun withEditor(document: Document, standard: Document): Document =
    withResident(withModule(document, EditorModule.ID), standard, EDITOR)

/** [document] with the resident of [kind] in its start composition as [standard] has it, where it has none of that kind. */
internal fun withResident(document: Document, standard: Document, kind: WidgetKind): Document {
    val name = document.start
    val composition = document.compositions[name] ?: return document
    val record = standard.compositions.values.flatMap { it.residents.widgets }.firstOrNull { it.kind == kind } ?: return document
    if (composition.widgets().any { it.kind == kind }) return document
    val residents = composition.residents.copy(widgets = composition.residents.widgets + record)
    return document.copy(compositions = document.compositions + (name to composition.copy(residents = residents)))
}

private fun readDone(steps: Path): Set<String> {
    if (!Files.isRegularFile(steps)) return emptySet()
    return try {
        Steps.json.decodeFromString(Steps.serializer(), readUtf8(steps)).done
    } catch (e: Exception) {
        log.warn("The record of the interface's steps in {} could not be read, every step is looked at again", steps, e)
        emptySet()
    }
}

/** The one-time steps done to the person's document in this data directory, by name. */
@Serializable
private data class Steps(val done: Set<String> = emptySet()) {
    companion object {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}

private const val EDITOR_STEP = "editor"
private const val EFFECTS_STEP = "background-effects"
private const val STAGE_STEP = "home-stage"
private const val LIBRARY_STEP = "library-at-home"
private const val ACCOUNTS_STEP = "accounts-on-rail"
private val ACCOUNTS_MENU = WidgetKind("accounts.menu")
private val LIBRARY_PACKS = WidgetKind("library.packs")
private val NAV_ENTRY = WidgetKind("nav.entry")

/** What the library's page was drawn by. */
private val LibraryPageWidgets = listOf("screen.library", "library.header", "library.body").map(::WidgetKind)
private val LIBRARY_SCREEN = WidgetKind("screen.library")
private val HOME_SCREEN = WidgetKind("screen.home")
private val HOME_SLOT = SlotId("main")

/** What the home was made of before the stage. */
internal val HomeBeforeTheStage: List<WidgetKind> = listOf("home.new.empty", "home.new.continue", "home.new.whatsnew", "home.new.packlist").map(::WidgetKind)
private val BACKGROUND_SCREEN = WidgetKind("screen.background")
private val EFFECTS_SLOT = SlotId("effects")

/** Where under the data directory the steps done to the person's document are recorded, beside the document. */
internal const val INTERFACE_STEPS_FILE = "interface-steps.json"
private val EDITOR = WidgetKind("editor.arrange")
