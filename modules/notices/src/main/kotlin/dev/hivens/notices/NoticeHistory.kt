package dev.hivens.notices

import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.PersistedNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText

/**
 * Every notice posted, newest first, the last [cap] of them, kept across runs in [file], or for the run where there is
 * none.
 *
 * [save] runs a write where the host runs its own, one after another, and asks for the content only then, so what is
 * written is the history as it stands by that time. A step of progress is kept in memory alone.
 */
internal class NoticeHistory(
    private val file: Path?,
    private val cap: Int = DEFAULT_CAP,
    private val save: (content: () -> String) -> Unit,
) {
    private val state = MutableStateFlow(load())
    val log: StateFlow<List<PersistedNotification>> = state.asStateFlow()

    fun record(entry: PersistedNotification) {
        state.update { merged(it, entry) }
        if (entry.kind != Kind.Progress) persist()
    }

    fun clear() {
        state.value = emptyList()
        persist()
    }

    fun remove(gone: (PersistedNotification) -> Boolean) {
        state.update { it.filterNot(gone) }
        persist()
    }

    // A run of progress of one source is one entry, as it is on the board.
    private fun merged(current: List<PersistedNotification>, entry: PersistedNotification): List<PersistedNotification> {
        val head = current.firstOrNull()
        val sameRun = entry.kind == Kind.Progress && head?.kind == Kind.Progress && head.sourceKey == entry.sourceKey
        return (listOf(entry) + if (sameRun) current.drop(1) else current).take(cap)
    }

    private fun persist() = save { json.encodeToString(HistoryFile.serializer(), HistoryFile(items = state.value)) }

    private fun load(): List<PersistedNotification> {
        if (file == null || !Files.exists(file)) return emptyList()
        return try {
            json.decodeFromString(HistoryFile.serializer(), file.readText()).items.take(cap)
        } catch (e: Exception) {
            logger.warn("The history of notices in {} could not be read and starts empty", file, e)
            emptyList()
        }
    }

    @Serializable
    private data class HistoryFile(val version: Int = 1, val items: List<PersistedNotification>)

    companion object {
        const val DEFAULT_CAP: Int = 200
        private val logger = LoggerFactory.getLogger(NoticeHistory::class.java)
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
    }
}
