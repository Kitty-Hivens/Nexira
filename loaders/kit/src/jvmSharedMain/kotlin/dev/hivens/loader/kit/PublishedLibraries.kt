package dev.hivens.loader.kit

import dev.hivens.launch.api.loader.LoaderFetch

/** Where Mojang keeps its libraries, which is what a library named with no address of its own stands for. */
const val MOJANG_LIBRARIES: String = "https://libraries.minecraft.net"

/**
 * The sha1 a repository publishes beside [url], or null when it publishes none, for a profile that names a library
 * and no digest of it.
 *
 * Any other failure is thrown: answered as "none", it would be kept with the profile and leave that library
 * unverified for good.
 */
suspend fun LoaderFetch.publishedSha1(url: String): String? =
    textOrNull("$url.sha1")?.trim()?.take(40)?.takeIf { SHA1.matches(it) }

private val SHA1 = Regex("^[0-9a-fA-F]{40}$")
