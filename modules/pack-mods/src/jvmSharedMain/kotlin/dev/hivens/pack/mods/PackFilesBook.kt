package dev.hivens.pack.mods

import dev.hivens.pack.mods.api.PackFilesView
import dev.hivens.packs.api.PackRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** The packs somebody showed, each by a model of its own, which leaves with the pack. */
internal class PackFilesBook(private val packs: PackRepository, private val tools: PackFilesTools, private val scope: CoroutineScope) {
    private val models = ConcurrentHashMap<String, PackFilesModel>()
    private val _views = MutableStateFlow<Map<String, PackFilesView>>(emptyMap())
    val views: StateFlow<Map<String, PackFilesView>> = _views.asStateFlow()

    init {
        val _ = scope.launch {
            packs.observe().collect { all ->
                val records = all.associateBy { it.id }
                for ((id, model) in models) {
                    val record = records[id]
                    if (record != null) model.follow(record) else drop(id)
                }
            }
        }
    }

    /** The model of the pack [id], made the first time it is asked for, or null where there is no such pack. */
    fun of(id: String): PackFilesModel? {
        val record = packs.observe().value.firstOrNull { it.id == id } ?: return null
        return models.computeIfAbsent(id) {
            PackFilesModel(record, tools, scope) { view -> if (models.containsKey(id)) _views.update { it + (id to view) } }
        }
    }

    private fun drop(id: String) {
        models.remove(id)?.close()
        _views.update { it - id }
    }
}
