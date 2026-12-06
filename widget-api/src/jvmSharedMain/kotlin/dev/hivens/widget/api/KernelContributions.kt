package dev.hivens.widget.api

import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution

/**
 * The kinds of contribution the widget kernel itself takes. The ones the modules compiled into the
 * launcher declare in their own APIs come on top (see [CompiledModule.contributionKinds]), and a kind a
 * module carries that nothing declares is never read.
 *
 * [BootAnswers] is a kind of the kernel's too and is deliberately absent: it is asked only of the modules
 * compiled into the build, before any jar is loaded, so reading it out of a jar would promise something
 * nothing ever asks for.
 */
object KernelContributions {
    /** The kinds read out of every jar. */
    val kinds: List<Class<out ModuleContribution>> = listOf(
        ScreenEffect::class.java,
        ParticleContribution::class.java,
        KeyContribution::class.java,
        WidgetContribution::class.java,
    )
}
