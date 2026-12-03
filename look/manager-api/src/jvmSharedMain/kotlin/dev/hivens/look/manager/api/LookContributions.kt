package dev.hivens.look.manager.api

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import dev.hivens.widget.api.BootContext
import dev.hivens.services.LevelServices
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.model.ApiVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.reflect.KClass

/**
 * One axis of the look, colour or motion or one a module invents: the questions its contract names, as
 * the type [A] of its answers, and the answers that hold where no provider answers ([base]).
 *
 * A contract module carries it as an object, `object Wobble : LookAxis<Wobble>("mymodule.wobble", ...)`,
 * and the manager takes it from every module brought in. The first module to bring an axis of an [id]
 * has it, and a later one bringing the same id is refused. Every provider of the axis answers in [A],
 * and a widget reads the answers through [local].
 *
 * A class rather than an interface so it can grow, and so [local] is made here and nowhere else: the
 * manager provides the answers under the axis's own local and nothing more, so an axis cannot reach
 * into what the host provides around it.
 *
 * No contract depends on another contract: the module that carries an axis compiles against this API
 * and no other axis's. A provider may compile against other contracts' types, never against another
 * provider. A question asked in another axis's terms takes that axis's answers as an argument, or reads
 * that axis's [local] while it draws, so it never holds answers it captured when it was opened. The
 * manager resolves each axis on its own, with no order between axes, and outside composition both axes
 * are read from one [LookSnapshot]. Whether it is dark now is the colour axis's answer alone, which
 * every other axis that cares reads.
 *
 * Carried like any other contribution: a jar lists it as a service under this class's name,
 * `META-INF/services/dev.hivens.look.manager.api.LookAxis`, and names [LookApi.ID] in its manifest.
 */
abstract class LookAxis<A : Any>(
    /** The axis's id, which packs and the person's choice name it by. */
    final override val id: String,
    /**
     * The version of the axis's contract. A provider says which it was built against
     * ([LookProvider.contract]), and one this version does not serve is refused.
     */
    val contract: ApiVersion,
    /** The type of the answers, which every provider's answers are held to. */
    val type: KClass<A>,
    /** The answers where no provider answers: neutral, and complete for every question of the axis. */
    val base: A,
) : ModuleContribution {

    /**
     * Where a widget reads the answers, [base] outside any look. A change of one answer recomposes only
     * what reads it.
     */
    val local: ProvidableCompositionLocal<A> = compositionLocalOf { base }
}

/**
 * One way to answer an axis: the answers of the axis [axis] in the family [family], which a pack or the
 * person's choice names it by.
 *
 * The manager opens a provider only while the person's choice, or a subtree's, needs it ([open]), off
 * the thread that asked, and closes what it opened when that stops. Two providers of one family for
 * one axis are never both used: the first module to bring one has it.
 *
 * Everything behind its answers is its own: its variants and what switches them, a blur, its settings,
 * its keys, and how other modules extend it. The manager knows none of it. Where any of it changes the
 * answers, the provider hands the new answers through [LookAnswers.answers].
 *
 * Carried like any other contribution: a jar lists it as a service under this interface's name,
 * `META-INF/services/dev.hivens.look.manager.api.LookProvider`, and names [LookApi.ID] in its manifest.
 */
interface LookProvider<A : Any> : ModuleContribution {
    /**
     * Its id among its module's contributions, which [ModuleContribution] asks of every one, made of its
     * axis and family. What a pack and the choice name it by is [family].
     */
    override val id: String get() = "$axis:$family"

    /** The id of the axis it answers. */
    val axis: String

    /** The family it belongs to, `nx` or `material`, which a pack names it by for its axis. */
    val family: String

    /** The version of the axis's contract it was built against. One the axis's version does not serve is refused. */
    val contract: ApiVersion

    /**
     * The family of the same axis this one stands on, or null where it stands on nothing: it takes that
     * provider's answers and changes what it has another answer to. The manager opens that provider first
     * and hands its answers to [open] ([LookContext.under]), and opens this one again where it goes or
     * comes back. Where no provider of the family is there, or it fails, this one stands on the axis's base
     * answers. Families that stand on each other in a circle are refused, all of them.
     *
     * A family is named and never compiled against, so either module can be taken away. A module that does
     * not run without the other says so as well, in what it requires.
     */
    val basedOn: String? get() = null

    /**
     * Its answers, ready at once and as they change, until they are closed. Called only when the choice
     * needs it, and never on the thread that draws. Whatever it throws, a cancellation of its own
     * included, or answers that are not of the axis's type, cost only this provider: the axis goes on
     * down the choice as if the provider were not there.
     */
    fun open(context: LookContext): LookAnswers<A>
}

/** What the manager hands a provider it opens. It grows with what the manager answers, so a provider never implements it. */
interface LookContext {
    /** Cancelled when the manager closes the provider's answers, so the work the provider started stops with them. Runs off the drawing thread. */
    val coroutineScope: CoroutineScope

    /**
     * The app services as the provider's own module sees them, its own settings stores among them and
     * no other module's. Before the host is up, what the host hands every module then, with no settings.
     */
    val services: LevelServices

    /**
     * Before the host is up, the boot context of the provider's own module: its files, and its settings
     * read and not kept. Null once the host is up, when [services] holds the settings. A provider answers
     * the same from either, so the window the launcher boots in opens in the look the shell then draws.
     */
    val boot: BootContext?

    /**
     * The answers the provider stands on as they change, see [LookProvider.basedOn]: the other provider's, or
     * the axis's base answers where it is not there. Null for a provider that stands on nothing. Read through
     * [under] in the axis's own type.
     */
    val under: StateFlow<Any>? get() = null
}

/** The answers the provider stands on, in the type of [axis], which it answers itself: the axis's base answers where it stands on nothing. */
@Suppress("UNCHECKED_CAST")
// The manager hands over answers of the axis's own type only, see [LookContext.under].
fun <A : Any> LookContext.under(axis: LookAxis<A>): StateFlow<A> = under as StateFlow<A>? ?: MutableStateFlow(axis.base)

/** A provider's answers while it is open. */
interface LookAnswers<out A> : AutoCloseable {
    /** The answers now, and every time they change. */
    val answers: StateFlow<A>

    /** Lets go of what the answers hold. Nothing by default. */
    override fun close() {}

    companion object {
        /** Answers that are [value] for as long as they are open. */
        fun <A> of(value: A): LookAnswers<A> = following(MutableStateFlow(value))

        /**
         * Answers made of those the provider stands on ([LookProvider.basedOn]): [answer] of them, now and
         * every time they change.
         */
        fun <A : Any> over(context: LookContext, axis: LookAxis<A>, answer: (under: A) -> A): LookAnswers<A> {
            val under = context.under(axis)
            val answers = MutableStateFlow(answer(under.value))
            context.coroutineScope.launch { under.collect { answers.value = answer(it) } }
            return following(answers)
        }

        /** Answers that are what [flow] holds. */
        fun <A> following(flow: StateFlow<A>): LookAnswers<A> = object : LookAnswers<A> {
            override val answers: StateFlow<A> = flow
        }
    }
}

/**
 * A look as data: the provider family it names for each axis, under its [id]. It names providers and
 * nothing else, so any setting of one is the provider's own.
 *
 * A pack need not name every axis: one it leaves out takes the default pack's provider ([LookApi.DEFAULT_PACK]),
 * and the axis's base answers where that names none either. A family no module brings is passed over the
 * same way. The first module to bring a pack of an id has it, and the default pack's id is kept for the
 * modules compiled into the launcher, so no jar becomes everyone's default.
 *
 * Carried like any other contribution: a jar lists it as a service under this interface's name,
 * `META-INF/services/dev.hivens.look.manager.api.LookPack`, and names [LookApi.ID] in its manifest.
 */
interface LookPack : ModuleContribution {
    /** The provider family for each axis it names, by axis id. */
    val providers: Map<String, String>
}
