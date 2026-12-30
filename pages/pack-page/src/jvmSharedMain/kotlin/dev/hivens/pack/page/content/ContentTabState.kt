package dev.hivens.pack.page.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.filepicker.api.FilePick
import dev.hivens.filepicker.api.FileRequest
import dev.hivens.filepicker.api.pickFiles
import dev.hivens.pack.mods.api.FileOwner
import dev.hivens.pack.mods.api.FilePick as PackFilePick
import dev.hivens.pack.mods.api.FileRef
import dev.hivens.pack.mods.api.FileSwap
import dev.hivens.pack.mods.api.FilesAdd
import dev.hivens.pack.mods.api.FilesPick
import dev.hivens.pack.mods.api.FilesRun
import dev.hivens.pack.mods.api.FilesSwitch
import dev.hivens.pack.mods.api.PackFile
import dev.hivens.pack.mods.api.PackFilesView
import dev.hivens.pack.mods.api.PackModsKeys
import dev.hivens.pack.mods.api.PackViewer
import dev.hivens.scope.CommandKey
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID

internal enum class ContentFilter(val kind: ProjectKind?) {
    All(null), Mods(ProjectKind.Mod), ResourcePacks(ProjectKind.ResourcePack), ShaderPacks(ProjectKind.ShaderPack)
}

/** Whether a row is on, off, or either. */
internal enum class ContentStatus { Any, Enabled, Disabled }

/** Who put a file there: the pack, or the player. */
internal enum class ContentOwner { Any, Pack, User }

/**
 * The axes that narrow WITHIN a section, as opposed to [ContentFilter], which
 * chooses the section itself. Optional is not a kind of thing -- it is a property
 * of a mod the pack curates -- and neither is on-or-off, or who added it, so none
 * of the three belongs in a row of section chips.
 */
internal data class ContentFilters(
    val optionalOnly: Boolean = false,
    val status: ContentStatus = ContentStatus.Any,
    val owner: ContentOwner = ContentOwner.Any,
) {
    /** How many axes are narrowing the list right now -- what the trigger badges. */
    val activeCount: Int =
        (if (optionalOnly) 1 else 0) +
            (if (status != ContentStatus.Any) 1 else 0) +
            (if (owner != ContentOwner.Any) 1 else 0)

    val isEmpty: Boolean get() = activeCount == 0
}

/** What the tab asks of the pack's files, each a command of [PackModsKeys]. Nothing happens where no module answers it. */
internal interface ContentCommands {
    fun <P> run(key: CommandKey<P>, payload: P)
}

/**
 * What the mods tab keeps of its own: the search, the filters, the ticks and the questions it is asking. What stands in
 * the pack, whose it is and what may be done to it comes whole in [view], and what the person does goes out as a command.
 */
@Stable
internal class ContentTabState(val packId: String, private val commands: ContentCommands, private val scope: CoroutineScope) {
    /** What stands in the pack, as the last composition read it. */
    var view by mutableStateOf(PackFilesView())

    /** The batch of updates this pack has in flight, or its last one. */
    var updateRun by mutableStateOf<FilesRun?>(null)

    var query by mutableStateOf("")
    var filter by mutableStateOf(ContentFilter.All)
    var filters by mutableStateOf(ContentFilters())

    var selectedKeys by mutableStateOf(emptySet<String>())
        private set
    var pendingDelete by mutableStateOf<PackFile?>(null)
        private set
    var pendingBulkDelete by mutableStateOf<List<PackFile>>(emptyList())
        private set

    /** How many updates the question before a batch is about, or 0 while it is not asked. */
    var pendingUpdateAll by mutableIntStateOf(0)
        private set

    /** Whether the optional axis has anything to offer: a filter with an empty list to show is worse than none. */
    val hasOptional: Boolean by derivedStateOf { view.files.orEmpty().any { it.optional } }

    /** Whether the pack placed anything here, which is what the owner axis sorts by. */
    val hasPackContent: Boolean by derivedStateOf { view.files.orEmpty().any { it.owner == FileOwner.Pack } }

    /** What the list shows: the files narrowed by the section, the filters and the search. */
    val visible: List<PackFile> by derivedStateOf { filterContent(view.files.orEmpty(), query, filter, filters) }

    /** How many rows there are before the filters narrow them. */
    val scannedCount: Int by derivedStateOf { view.files.orEmpty().size }

    /** The ticked rows, in list order. */
    val picked: List<PackFile> by derivedStateOf { view.files.orEmpty().filter { it.selectionKey() in selectedKeys } }

    /**
     * How many of [picked] the pack owns. Anything may be ticked, and naming the count is the difference between a dead
     * button and one that explains itself.
     */
    val lockedCount: Int by derivedStateOf { picked.count { it.locked } }

    val updates: List<PackFile> by derivedStateOf { view.files.orEmpty().filter { it.update != null } }

    /** Whether there is a file an update could be of at all. */
    val offersUpdates: Boolean by derivedStateOf { view.files.orEmpty().any { it.canDelete } }

    val canAddMods: Boolean get() = ProjectKind.Mod in view.takes

    fun toggle(file: PackFile, on: Boolean) = commands.run(PackModsKeys.Switch, FilesSwitch(packId, listOf(file.ref), on))

    fun setEnabledForSelection(on: Boolean) {
        commands.run(PackModsKeys.Switch, FilesSwitch(packId, picked.map { it.ref }, on))
        clearSelection()
    }

    fun setSelected(key: String, on: Boolean) {
        selectedKeys = if (on) selectedKeys + key else selectedKeys - key
    }

    fun clearSelection() {
        selectedKeys = emptySet()
    }

    /**
     * Copies files into the folder the active filter points at, mods by default. The dialog belongs to the window
     * through [pick], null where it offers none. The answer is awaited on the screen's scope, so files picked after the
     * tab has gone are not added.
     */
    fun addFiles(pick: ((FilePick) -> Unit)?, title: String) {
        pick ?: return
        scope.launch {
            val kind = filter.kind ?: ProjectKind.Mod
            val extensions = if (kind == ProjectKind.Mod) listOf("jar") else listOf("zip")
            val files = pickFiles(pick, FileRequest(title = title, extensions = extensions, multiple = true)).getOrNull()
            if (!files.isNullOrEmpty()) commands.run(PackModsKeys.Add, FilesAdd(packId, kind, files))
        }
    }

    fun requestDelete(file: PackFile) {
        pendingDelete = file
    }

    fun requestBulkDelete() {
        pendingBulkDelete = picked
    }

    fun cancelDelete() {
        pendingDelete = null
        pendingBulkDelete = emptyList()
    }

    /** A delete of many takes the ticks down with it. One from a row's own menu leaves a selection alone. */
    fun confirmDelete() {
        val single = pendingDelete
        val targets = if (single != null) listOf(single) else pendingBulkDelete
        cancelDelete()
        if (targets.isEmpty()) return
        commands.run(PackModsKeys.Delete, FilesPick(packId, targets.map { it.ref }))
        if (single == null) clearSelection()
    }

    fun check() = commands.run(PackModsKeys.Check, packId)

    fun requestUpdateAll() {
        pendingUpdateAll = updates.size
    }

    fun cancelUpdateAll() {
        pendingUpdateAll = 0
    }

    fun updateAll() {
        pendingUpdateAll = 0
        commands.run(PackModsKeys.Update, FilesPick(packId, updates.map { it.ref }))
    }

    fun update(file: PackFile) = commands.run(PackModsKeys.Update, FilesPick(packId, listOf(file.ref)))

    fun findPage(file: PackFile) = commands.run(PackModsKeys.FindPage, PackFilePick(packId, file.ref))

    fun openVersions(file: PackFile) = commands.run(PackModsKeys.ShowBuilds, PackFilePick(packId, file.ref))

    fun closeVersions() = commands.run(PackModsKeys.HideBuilds, packId)

    fun switchTo(file: FileRef, build: ProjectBuild) = commands.run(PackModsKeys.Swap, FileSwap(packId, file, build))
}

/** The state of the tab for the pack [packId], which is shown for as long as this is composed. */
@Composable
internal fun rememberContentTabState(packId: String): ContentTabState {
    val scope = rememberCoroutineScope()
    val commands = rememberContentCommands()
    val state = remember(packId) { ContentTabState(packId, commands, scope) }
    DisposableEffect(state) {
        val viewer = PackViewer(packId, "pack.page.${UUID.randomUUID()}")
        commands.run(PackModsKeys.Show, viewer)
        onDispose { commands.run(PackModsKeys.Hide, viewer) }
    }
    val view = rememberScopedSource(PackModsKeys.Packs).valueOrNull()?.get(packId)
    val run = rememberScopedSource(PackModsKeys.Runs).valueOrNull()?.get(packId)
    SideEffect {
        state.view = view ?: PackFilesView()
        state.updateRun = run
    }
    return state
}

@Composable
private fun rememberContentCommands(): ContentCommands {
    val now = HashMap<String, ((Any?) -> Unit)?>()
    for (key in COMMANDS) now[key.id] = commandOf(key)
    val held = remember { HeldCommands() }
    SideEffect { held.byId = now }
    held.first(now)
    return held
}

@Suppress("UNCHECKED_CAST")
@Composable
private fun commandOf(key: CommandKey<*>): ((Any?) -> Unit)? = rememberScopedCommand(key as CommandKey<Any?>)

private class HeldCommands : ContentCommands {
    var byId: Map<String, ((Any?) -> Unit)?> = emptyMap()

    /** Set before the first effects run, which show the pack. */
    fun first(now: Map<String, ((Any?) -> Unit)?>) {
        if (byId.isEmpty()) byId = now
    }

    override fun <P> run(key: CommandKey<P>, payload: P) {
        byId[key.id]?.invoke(payload)
    }
}

private val COMMANDS: List<CommandKey<*>> = with(PackModsKeys) {
    listOf(Show, Hide, Switch, Delete, Add, Check, Update, Swap, ShowBuilds, HideBuilds, FindPage)
}

/** The section chips, the filter panel and the search box, over the files. */
internal fun filterContent(files: List<PackFile>, query: String, filter: ContentFilter, filters: ContentFilters = ContentFilters()): List<PackFile> =
    files.filter { file ->
        (filter.kind == null || file.ref.kind == filter.kind) &&
            (!filters.optionalOnly || file.optional) &&
            when (filters.owner) {
                ContentOwner.Any -> true
                ContentOwner.Pack -> file.owner == FileOwner.Pack
                ContentOwner.User -> file.owner == FileOwner.Person
            } &&
            when (filters.status) {
                ContentStatus.Any -> true
                ContentStatus.Enabled -> file.on
                ContentStatus.Disabled -> !file.on
            } &&
            (query.isBlank() || file.title.contains(query, ignoreCase = true) || file.ref.name.contains(query, ignoreCase = true))
    }

/** A line for each of [files] that has an update, with the version it goes from and to, ordered as the rows are called. */
internal fun updateLines(files: List<PackFile>): String =
    files.sortedBy { it.title.lowercase() }.mapNotNull { file ->
        file.update?.let { "${file.title}: " + listOfNotNull(it.from, it.to).joinToString(" \u2192 ") }
    }.joinToString("\n")

/** Two folders can hold files of one name, so the kind is in the key. */
internal fun PackFile.selectionKey(): String = "${ref.kind}:${ref.name}"
