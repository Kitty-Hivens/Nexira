package dev.hivens.catalogue

import dev.hivens.pack.content.ContentKind
import dev.hivens.catalogue.api.ProjectKind

// The engine's records as the catalogue API carries them: plain data, named the way the
// API names it, with nothing a module could not have compiled against. What a source
// answers it maps itself. What is left here is the content a pack holds.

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
