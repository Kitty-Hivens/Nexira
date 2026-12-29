package dev.hivens.packs.notices

import dev.hivens.packs.api.BuildsLook
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The packs whose builds are on screen, each with how many pages show them: a page that fades out leaves after the next has come. */
internal class LookedAt {
    private val _packs = MutableStateFlow<Map<String, Int>>(emptyMap())
    val packs: StateFlow<Map<String, Int>> = _packs.asStateFlow()

    fun note(look: BuildsLook) = _packs.update { all ->
        val pages = (all[look.packId] ?: 0) + if (look.looking) 1 else -1
        if (pages > 0) all + (look.packId to pages) else all - look.packId
    }
}
