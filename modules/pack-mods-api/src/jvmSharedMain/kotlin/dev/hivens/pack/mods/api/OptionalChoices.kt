package dev.hivens.pack.mods.api

import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.ContentToggle
import dev.hivens.packs.api.PackInstance
import kotlinx.coroutines.Deferred

/** Which of the mods a build leaves to the person are on. A service of the module that answers [PackModsApi]. */
interface OptionalChoices {
    /**
     * Keeps [toggles] on the record of [pack] and switches the files to match, with no network. [contents] is what the
     * installed build holds, as the caller read it. The work is the app's, so it reaches the disk wherever the person goes.
     *
     * Every call carries the whole choice, so a later one replaces an earlier that has not run. False where the choice
     * could not be written, and the record is then as it was. One that was replaced answers true: how the choice ends is
     * the later call's to say.
     */
    fun choose(pack: PackInstance, contents: BuildContents, toggles: List<ContentToggle>): Deferred<Boolean>
}
