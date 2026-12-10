package hivens.ui

import dev.hivens.ui.main as launch

/**
 * The entry point an installed launcher from before the package moved looks for, forwarding to the one that exists.
 *
 * An installed launcher is the wrapper: it starts the newest set an update made, and it names that set's main class
 * from a constant compiled into itself. In a build from before the project's package went from `hivens` to
 * `dev.hivens`, that constant reads `hivens.ui.MainKt`, which no set built since contains. The JVM then exits before
 * it reaches any code of ours, the wrapper reads that as a set that will not start, marks the set, points back and
 * runs itself. It does the same to every set an update makes afterwards, so such an install never moves again and
 * says nothing about why.
 *
 * Only the set can answer it. Those wrappers are already on people's machines and nothing shipped later changes what
 * they ask for, so the one thing that helps is for the set to carry what they are looking for.
 *
 * This can go once nothing naming the old class runs anywhere. That is not a thing anybody can measure, so it ends
 * by decision rather than by evidence.
 */
fun main(args: Array<String>) = launch(args)
