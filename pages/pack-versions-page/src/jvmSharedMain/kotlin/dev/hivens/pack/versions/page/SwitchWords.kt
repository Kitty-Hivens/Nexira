package dev.hivens.pack.versions.page

import dev.hivens.i18n.api.Strings
import dev.hivens.pack.content.ModRoster
import dev.hivens.pack.content.PackFileRecord
import dev.hivens.pack.ui.kit.LoaderNames
import dev.hivens.pack.ui.kit.shortNameList
import dev.hivens.packs.api.CompatChange
import dev.hivens.packs.api.PackBuild
import dev.hivens.packs.api.UpdateCheck
import java.nio.file.Path

/**
 * The names of the mods in [folder] the pack did not place. An update leaves them where they are, whatever loader it moves
 * the pack to. None where nothing recorded what the pack placed, since then nobody can tell whose a mod is.
 */
internal fun addedMods(folder: Path, roster: ModRoster): List<String> {
    val placed = PackFileRecord.placedIn(folder)?.filterTo(HashSet()) { it.startsWith(MODS) } ?: return emptyList()
    val atTop = placed.map { it.removePrefix(MODS) }.filter { '/' !in it }
    return roster.strays(folder, atTop.associateWith { "" }, placed).strays.map { it.removePrefix(MODS) }
}

/**
 * What a person agrees to by confirming [preview]: the two builds, the files where the source says which, and the mods of
 * their own that stay under another loader. [installed] and [target] tell two builds of one number apart.
 */
internal fun switchWords(preview: UpdateCheck.Available, installed: PackBuild?, target: PackBuild?, added: List<String>, loaders: LoaderNames, s: Strings): String {
    val alike = preview.fromVersion == preview.toVersion
    fun name(version: String?, build: PackBuild?): String {
        val runsOn = listOfNotNull(build?.minecraftVersion, build?.loaderName?.let(loaders::get)).joinToString(" ")
        return if (alike && runsOn.isNotEmpty()) "${version ?: "?"} ($runsOn)" else version ?: "?"
    }
    return buildList {
        add(s.text("packVersionsConfirmBody", name(preview.fromVersion, installed), name(preview.toVersion, target)))
        // The plan is absent for a source that cannot describe the change without being handed the pack.
        preview.plan?.let { plan ->
            add(s.text("packVersionsPlanCounts", plan.toAdd.size, plan.toUpdate.size, plan.toDelete.size))
            if (plan.conflicts.isNotEmpty()) add(s.text("packVersionsConflicts", plan.conflicts.size))
        }
        if (preview.compat == CompatChange.LoaderSwap && added.isNotEmpty()) add(s.text("packVersionsOwnMods", added.size, shortNameList(added)))
    }.joinToString("\n")
}

private const val MODS = "mods/"
