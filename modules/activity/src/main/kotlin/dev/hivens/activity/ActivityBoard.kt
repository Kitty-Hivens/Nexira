package dev.hivens.activity

import dev.hivens.activity.api.Activity
import dev.hivens.activity.api.ActivityAction
import dev.hivens.activity.api.ActivityCall
import dev.hivens.activity.api.ActivityPhase
import dev.hivens.activity.api.ActivityReport
import dev.hivens.activity.api.isTerminal
import dev.hivens.clock.Clock
import dev.hivens.clock.SystemClock
import dev.hivens.redaction.Redactor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The work of every source as one list, fit for a surface that is always on screen.
 *
 * - **Machine text is redacted on the way in.** A failure's reason is an exception message, and the HTTP layer folds the
 *   response body into it, so whatever an endpoint returned would stand on screen until dismissed. The title is a name a
 *   person chose and is left alone.
 * - **Progress is published at most once per [progressEvery].** Compose composes on one thread, and a download ticks
 *   faster than a measure needs redrawing. An activity that appears, ends or changes what it offers is published at once.
 * - **An end leaves by itself after [endedFor], a failure does not.** It may be the only record of the problem. Both are
 *   capped, the oldest going first and failures last. Work in progress is never dropped, or its cancel would go with it.
 */
class ActivityBoard(
    private val scope: CoroutineScope,
    private val clock: Clock = SystemClock,
    private val progressEvery: Duration = 250.milliseconds,
    private val endedFor: Duration = 4.seconds,
    private val maxEnded: Int = 12,
    private val maxFailed: Int = 8,
) {
    private class Entry(val activity: Activity, val calls: Map<ActivityAction, ActivityCall>)

    private val lock = Any()

    /** By full key, in the order they appeared. */
    private val entries = LinkedHashMap<String, Entry>()

    /** What each source listed last, by full key. Tells an end already seen from a new one. */
    private val listed = HashMap<String, Map<String, ActivityReport>>()

    /** What takes an ended entry off after [endedFor]. */
    private val leaving = HashMap<String, Job>()

    private var pending: Job? = null

    private val _activities = MutableStateFlow<List<Activity>>(emptyList())

    val activities: StateFlow<List<Activity>> = _activities.asStateFlow()

    /** [reports] is everything [source] has now. Work it listed as running and lists no more is over and leaves. */
    fun take(source: String, reports: List<ActivityReport>) = synchronized(lock) {
        val now = reports.associateBy { "$source/${it.key}" }
        val before = listed.put(source, now).orEmpty()
        var news = false
        var progress = false
        before.forEach { (key, last) ->
            if (key !in now && (!last.phase.isTerminal || !last.lasting) && remove(key)) news = true
        }
        now.forEach { (key, report) ->
            val last = before[key]
            if (last == report) return@forEach
            // The same end told again of an entry that has left: nothing happened to it since.
            if (report.phase.isTerminal && last?.phase == report.phase && key !in entries) return@forEach
            if (put(key, report)) news = true else progress = true
        }
        when {
            news -> publish()
            progress -> publishSoon()
        }
    }

    /** [source] is no longer read: its work leaves, ended or not. */
    fun gone(source: String) = synchronized(lock) {
        val left = listed.remove(source).orEmpty().keys.filter(::remove)
        if (left.isNotEmpty()) publish()
    }

    /** Takes an entry that ended off the list. One in progress stays: it is not the record that is unwanted then. */
    fun dismiss(key: String) = synchronized(lock) {
        if (entries[key]?.activity?.phase?.isTerminal == true && remove(key)) publish()
    }

    /** What does [action] to the entry [key], as its source last told it, or null where it offers none. */
    fun callOf(key: String, action: ActivityAction): ActivityCall? = synchronized(lock) { entries[key]?.calls?.get(action) }

    /** Answers whether this is news, or only progress. */
    private fun put(key: String, report: ActivityReport): Boolean {
        val previous = entries[key]?.activity
        val now = clock.nowMillis()
        val activity = Activity(
            key = key,
            kind = report.kind,
            title = report.title,
            iconUrl = report.iconUrl,
            phase = report.phase.redacted(),
            // Work started again under its old key is new work.
            startedAtMillis = previous?.takeUnless { it.phase.isTerminal && !report.phase.isTerminal }?.startedAtMillis ?: now,
            updatedAtMillis = now,
            actions = report.actions.keys,
        )
        entries[key] = Entry(activity, report.actions)
        leaving.remove(key)?.cancel()
        if (activity.phase is ActivityPhase.Succeeded || activity.phase is ActivityPhase.Cancelled) leaveLater(key)
        holdToCaps()
        return previous == null || activity.copy(phase = previous.phase, updatedAtMillis = previous.updatedAtMillis) != previous ||
            activity.phase::class != previous.phase::class
    }

    private fun leaveLater(key: String) {
        leaving[key] = scope.launch {
            delay(endedFor)
            synchronized(lock) {
                // Cancelled under the lock by whatever replaced the entry, which this may have been waiting for.
                if (leaving[key] === coroutineContext[Job] && remove(key)) publish()
            }
        }
    }

    private fun remove(key: String): Boolean {
        leaving.remove(key)?.cancel()
        return entries.remove(key) != null
    }

    private fun holdToCaps() {
        val ended = entries.values.map { it.activity }.filter { it.phase.isTerminal }
        val (failed, rest) = ended.partition { it.phase is ActivityPhase.Failed }
        failed.dropLast(maxFailed).forEach { remove(it.key) }
        val left = rest + failed.takeLast(maxFailed)
        left.take((left.size - maxEnded).coerceAtLeast(0)).forEach { remove(it.key) }
    }

    private fun publish() {
        pending?.cancel()
        pending = null
        _activities.value = entries.values.map { it.activity }
    }

    private fun publishSoon() {
        if (pending != null) return
        pending = scope.launch {
            delay(progressEvery)
            synchronized(lock) { if (pending === coroutineContext[Job]) publish() }
        }
    }

    private fun ActivityPhase.redacted(): ActivityPhase = when (this) {
        is ActivityPhase.Running -> copy(detail = detail?.let(Redactor::redact))
        is ActivityPhase.Failed -> copy(reason = reason?.let(Redactor::redact))
        ActivityPhase.Succeeded, ActivityPhase.Cancelled -> this
    }
}
