package dev.hivens.packs

import dev.hivens.packs.instance.PackInstanceService
import dev.hivens.packs.sources.SourceStatus
import dev.hivens.packs.sources.SourceWorks
import dev.hivens.packs.api.PackAbilities
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.ReattachTarget
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transformLatest

/**
 * What the sources of each of [packs] let be done to it, by pack id, read again when [sourcesChanged]. A detached pack is
 * named by its own name until its source has said what it calls the pack.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun packAbilities(
    packs: Flow<List<PackInstance>>,
    sourcesChanged: Flow<*>,
    sources: SourceWorks,
    instances: PackInstanceService,
): Flow<Map<String, PackAbilities>> {
    // What a source called a pack holds for the run, so a change of the packs asks only about new ones.
    val names = ConcurrentHashMap<PackReference, String>()
    return combine(packs.distinctUntilChangedBy { all -> all.map { listOf(it.id, it.packRef, it.forkedFrom, it.displayName) } }, sourcesChanged) { all, _ -> all }
        .transformLatest { all ->
            var known = all.associate { it.id to abilitiesOf(it, names, sources, instances) }
            emit(known)
            all.filter { known[it.id]?.reattach?.loaded == true && it.forkedFrom?.let(names::containsKey) != true }.forEach { pack ->
                val name = sourceName(pack, instances) ?: return@forEach
                pack.forkedFrom?.let { names[it] = name }
                known = known + (pack.id to known.getValue(pack.id).copy(reattach = ReattachTarget(name)))
                emit(known)
            }
        }
        // The first question of a source may open it.
        .flowOn(Dispatchers.IO)
}

private fun abilitiesOf(pack: PackInstance, names: Map<PackReference, String>, sources: SourceWorks, instances: PackInstanceService): PackAbilities = PackAbilities(
    repair = (sources.status(pack.packRef.origin) as? SourceStatus.Loaded)?.work?.repairer != null,
    reattach = when {
        instances.canReattach(pack) -> ReattachTarget(pack.forkedFrom?.let(names::get) ?: pack.displayName.ifBlank { pack.forkedFrom?.id.orEmpty() })
        else -> instances.reattachSourceMissing(pack)?.let { ReattachTarget(it.id, loaded = false) }
    },
    detachUndoable = instances.canReattachAfterDetach(pack),
)

private suspend fun sourceName(pack: PackInstance, instances: PackInstanceService): String? = try {
    instances.reattachSourceName(pack)
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}
