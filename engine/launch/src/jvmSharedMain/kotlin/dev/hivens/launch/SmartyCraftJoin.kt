package dev.hivens.launch

import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.SignInNeed

/** Whether the pack joins a server of SmartyCraft, whose sessions the game has to check with it and not with Mojang. */
internal val CachedManifestSnapshot.joinsSmartyCraft: Boolean
    get() = authRequirement?.let { it.provider == SignInNeed.SMARTYCRAFT && it.server != null } == true
