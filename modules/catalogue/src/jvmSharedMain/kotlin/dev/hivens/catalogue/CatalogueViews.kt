package dev.hivens.catalogue

import dev.hivens.pack.content.ContentKind
import dev.hivens.catalogue.api.InstallProblem
import dev.hivens.catalogue.api.InstallRefusal
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.SkipReason
import dev.hivens.launcher.instance.ContentInstaller
import dev.hivens.launcher.instance.ModInstaller

// The engine's records as the catalogue API carries them: plain data, named the way the
// API names it, with nothing a module could not have compiled against. What a source
// answers it maps itself. What is left here is the content a pack holds and the installs.

internal fun ContentKind.toProjectKind(): ProjectKind = when (this) {
    ContentKind.Mod -> ProjectKind.Mod
    ContentKind.ResourcePack -> ProjectKind.ResourcePack
    ContentKind.ShaderPack -> ProjectKind.ShaderPack
}

internal fun ProjectKind.toContentKind(): ContentKind = when (this) {
    ProjectKind.Mod -> ContentKind.Mod
    ProjectKind.ResourcePack -> ContentKind.ResourcePack
    ProjectKind.ShaderPack -> ContentKind.ShaderPack
}

internal fun ContentInstaller.Refusal.toView(): InstallRefusal = when (this) {
    ContentInstaller.Refusal.GameRunning -> InstallRefusal.GameRunning
    is ContentInstaller.Refusal.Busy -> InstallRefusal.Busy
}

internal fun ContentInstaller.Skip.toReason(): SkipReason = when (this) {
    is ContentInstaller.Skip.Present -> SkipReason.Present
    is ContentInstaller.Skip.AlreadyInstalled -> SkipReason.AlreadyInstalled
    is ContentInstaller.Skip.NoBuild -> SkipReason.NoBuild
    is ContentInstaller.Skip.LookupFailed -> SkipReason.LookupFailed
    is ContentInstaller.Skip.NotPlaceable -> SkipReason.NotPlaceable
    is ContentInstaller.Skip.NotAllowed -> SkipReason.NotAllowed
    is ContentInstaller.Skip.NameTaken -> SkipReason.NameTaken
    is ContentInstaller.Skip.Failed -> SkipReason.Failed
    is ContentInstaller.Skip.NotAttempted -> SkipReason.NotAttempted
    is ContentInstaller.Skip.TooDeep -> SkipReason.TooDeep
    is ContentInstaller.Skip.PackOwned -> SkipReason.PackOwned
    is ContentInstaller.Skip.SwitchedOff -> SkipReason.SwitchedOff
}

/** The problem an [outcome] reports, or null when what was asked for landed. */
internal fun problemOf(outcome: ModInstaller.Outcome): InstallProblem? {
    if (outcome.ok) return null
    outcome.refusal?.let { return InstallProblem.Refused(it.toView()) }
    return outcome.headLeftOut?.let { InstallProblem.LeftOut(it.toReason()) } ?: InstallProblem.NotLanded
}
