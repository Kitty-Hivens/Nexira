@file:JvmName("Path_nonAndroidKt")

package androidx.compose.ui.graphics

/**
 * [Path] under the name a module compiled once, against the desktop's Compose, calls it by.
 *
 * Compose keeps the functions each platform answers for itself in a file class named after the platform. A module that
 * is one JVM jar for every platform names the desktop's, and the phone answers it here. What modules call and the phone
 * lacks is told by `scripts/android-links.py`.
 */
@JvmName("Path")
fun pathOnPhone(): Path = Path()
