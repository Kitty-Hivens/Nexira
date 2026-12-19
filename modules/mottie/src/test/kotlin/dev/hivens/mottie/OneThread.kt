package dev.hivens.mottie

import java.awt.EventQueue
import java.util.concurrent.Callable
import java.util.concurrent.FutureTask

/**
 * Runs [block] on the thread Compose puts its own work off to where nobody says otherwise. A scene made in a test has
 * nobody to say it, unlike a window of the toolkit, and laid out on another thread it loses a node now and then.
 */
internal fun <T> onComposeThread(block: () -> T): T {
    val task = FutureTask(Callable { block() })
    EventQueue.invokeAndWait(task)
    return task.get()
}
