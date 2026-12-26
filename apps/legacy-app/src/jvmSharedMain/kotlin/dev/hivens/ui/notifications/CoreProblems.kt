package dev.hivens.ui.notifications

import dev.hivens.notices.api.Severity
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.Notices
import dev.hivens.app.information.api.AppInformation
import dev.hivens.i18n.api.Strings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * The parts of the host, by what the person loses when one does not start. A key
 * that cannot be made is told under its part, so one broken service is one notice
 * however many keys it backs. A key a module brought is told as that module, see
 * [CoreProblem.ModuleMissing].
 */
enum class CorePart {
    /** Signing in and out. */
    Session,

    /** Themes, the dark scheme and the language. */
    Appearance,

    /** The console. */
    Console,

    /** Anything else a key stands for. */
    Other,
}

/** A failure in the launcher's core the person has to be told about, because nothing on screen would say it. */
sealed interface CoreProblem {
    /** What the problem is told under. One notice per key. */
    val key: String

    /** A part of the core could not be made, so whatever reads its keys has nothing. */
    data class PartMissing(val part: CorePart, val cause: Throwable) : CoreProblem {
        override val key: String get() = "core:part:${part.name}"
    }

    /**
     * A module the launcher brought in could not make one of its keys, so whatever
     * reads its keys has nothing. Told once per module, however many of its keys and
     * levels fail, under the module's [name] as the person reads it.
     */
    data class ModuleMissing(val moduleId: String, val name: String, val cause: Throwable) : CoreProblem {
        override val key: String get() = "core:module:$moduleId"
    }
}

/** Where a [CoreProblem] is reported. The launcher's says it in the notification centre. */
interface CoreProblems {
    /** Says [problem]. Returns at once, whatever thread calls it. */
    fun report(problem: CoreProblem)
}

/**
 * [CoreProblems] as sticky notifications in the person's language. Sticky, because
 * each says that something the person relies on did not happen, and a toast that
 * ages out before it is read says nothing.
 *
 * Each problem is told once for the life of the process under its key, however many
 * times and from however many threads it is reported, so a part missing in every
 * window and in every reload is still one notice and one record in the history.
 *
 * The notice is put together and pushed on [dispatcher] under [scope], never on the
 * caller's thread: a report can come from inside a frame, and reading the language
 * waits on the settings lock, which a save holds across a file write. Logging is the
 * caller's, which knows what it was doing.
 */
class NotifiedCoreProblems(
    /** Where they are posted, null where nothing keeps notices. */
    private val notices: () -> Notices?,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val strings: () -> Strings,
) : CoreProblems {

    /** The keys told. */
    private val told = ConcurrentHashMap.newKeySet<String>()

    override fun report(problem: CoreProblem) {
        if (!told.add(problem.key)) return
        scope.launch(dispatcher) {
            val s = strings()
            val _ = notices()?.push(
                sourceKey = problem.key,
                sender    = AppInformation.found.name,
                iconUrl   = null,
                severity  = Severity.Critical,
                kind      = Kind.Sticky,
                title     = title(problem, s),
                body      = s.text("notifCorePartMissingBody"),
            )
        }
    }

    private fun title(problem: CoreProblem, s: Strings): String = when (problem) {
        is CoreProblem.PartMissing -> when (problem.part) {
            CorePart.Session -> s.text("notifCoreSessionMissingTitle")
            CorePart.Appearance -> s.text("notifCoreAppearanceMissingTitle")
            CorePart.Console -> s.text("notifCoreConsoleMissingTitle")
            CorePart.Other -> s.text("notifCorePartMissingTitle")
        }
        is CoreProblem.ModuleMissing -> s.text("notifCoreModuleMissingTitle", problem.name)
    }
}
