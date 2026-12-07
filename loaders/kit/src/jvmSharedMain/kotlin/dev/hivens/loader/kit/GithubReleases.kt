package dev.hivens.loader.kit

import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.launch.api.loader.LoaderVersionOption
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The releases of a GitHub repository that carry [asset], newest first, as loader
 * versions to pick from.
 *
 * Only for a picker. GitHub rate-limits unauthenticated calls per address, so a
 * launch never asks it, and a pack names its version instead of resolving a
 * latest here. A release flagged pre-release, or tagged alpha or beta, is marked
 * unstable: a loader that tags every build `-alpha` without the flag reads as stable otherwise.
 */
suspend fun githubReleaseVersions(
    setup: LoaderSetup,
    apiUrl: String,
    asset: (tag: String) -> String,
): List<LoaderVersionOption> {
    val text = setup.fetch.text(apiUrl)
    return setup.json.parseToJsonElement(text).jsonArray.mapNotNull { element ->
        val release = element.jsonObject
        val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        val assets = release["assets"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }
        if (asset(tag) !in assets) return@mapNotNull null
        val flagged = release["prerelease"]?.jsonPrimitive?.boolean == true
        LoaderVersionOption(tag, stable = !flagged && UNSTABLE.find(tag) == null)
    }
}

private val UNSTABLE = Regex("(?i)(alpha|beta|rc|pre)")
