package dev.hivens.update.module

import dev.hivens.update.api.ReleaseChannel
import dev.hivens.update.api.UpdateUrgency
import dev.hivens.update.sets.LauncherVersions
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.time.Duration
import java.time.Instant

private val log = LoggerFactory.getLogger("dev.hivens.update.module.GitHubReleases")

/**
 * What the person chose about launcher releases: whether pre-releases are taken ([prereleases]), whether nightlies are
 * ([nightlies], also true for anyone running a nightly), whether a floor the project publishes holds them
 * ([mandatoryHonoured]), and the languages release notes are read in, best first.
 */
data class ReleasePolicy(
    val prereleases: Boolean,
    val nightlies: Boolean,
    val mandatoryHonoured: Boolean,
    val languages: List<String>,
)

/**
 * The launcher's releases on GitHub, read for the newest one the person's channel may take and that carries a set for
 * [ReleaseLocation]'s platform.
 *
 * The channel rule: the release channel reads `/releases/latest`, which leaves out pre-releases. A pre-release channel
 * or nightlies read one page of `/releases` and take the highest version on it, not the first: publication order is
 * not version order, and a beta cut after a nightly leads the page while ranking below it. Nightlies are left out of
 * that page unless the person takes them. A release that carries no index for the platform is passed over, so one
 * published before sets existed, or one whose build for this platform comes later, is no update. One that has been out
 * for [BUILDS_COME_WITHIN] with a set for other platforms and none for this one is answered as not built here
 * ([ReleaseLocation.builtHere]), where nothing newer can be taken.
 *
 * What the update says about the release: its notes in the person's language off the `stable` branch, so a note
 * corrected after the release still arrives, else the copy frozen into its manifest, else its engineering notes
 * stitched from the releases between. It is critical where it or any release between declares `[CRITICAL]`, and
 * mandatory where the person keeps to the floor the project publishes and the running version is below it.
 *
 * A failure to read the release list throws, so the update says it could not look. The notes, the manifest and the
 * floor are each read where they can be and left out where not.
 *
 * [text] reads the body at a URL and throws where there is none to read, a status other than success included.
 */
class GitHubReleases(
    private val text: suspend (url: String) -> String,
    private val repo: String = REPO,
    private val clock: () -> Instant = Instant::now,
) {
    private val api = "https://api.github.com/repos/$repo"
    private val raw = "https://raw.githubusercontent.com/$repo"

    /**
     * The newest release newer than [running] that [policy] takes and that carries a set for [platform], else the newest
     * one that is not built for it, or null.
     */
    suspend fun locate(running: String, platform: String, policy: ReleasePolicy): ReleaseLocation? {
        val nightlies = policy.nightlies || ReleaseChannel.classify(running) == ReleaseChannel.Nightly
        val listed = policy.prereleases || nightlies
        val page = if (listed) releasesPage() else null
        val index = indexName(platform)
        val newer = (page?.filter { nightlies || ReleaseChannel.classify(it.version) != ReleaseChannel.Nightly } ?: listOf(latestRelease()))
            .filter { LauncherVersions.compare(it.version, running) > 0 }
            .sortedWith { a, b -> LauncherVersions.compare(b.version, a.version) }
        val release = newer.firstOrNull { it.assets.any { asset -> asset.name == index } }
            ?: return newer.firstOrNull(::builtForOthers)?.let { ReleaseLocation(it.version, bases = emptyList(), page = pageOf(it), builtHere = false) }

        val range = page ?: runCatching { releasesPage() }.getOrElse { e ->
            if (e is CancellationException) throw e
            log.debug("The release list could not be read for the notes and the critical marker", e)
            emptyList()
        }
        val floor = if (policy.mandatoryHonoured) channelMeta() else null
        val mandatory = floor?.mandatoryMinVersion?.removePrefix("v")?.takeIf { it.isNotBlank() }
            ?.let { LauncherVersions.compare(running, it) < 0 } == true
        val critical = isCritical(release) || criticalBetween(range, running, release.version) != null

        return ReleaseLocation(
            version = release.version,
            bases = listOf("https://github.com/$repo/releases/download/${release.tagName}"),
            notes = localizedNotes(release.tagName, policy.languages)
                ?: manifestHighlights(release)
                ?: stitchedChangelog(range, running, release.version).ifBlank { null },
            urgency = when {
                mandatory -> UpdateUrgency.Mandatory(floor.reason?.takeIf { it.isNotBlank() })
                critical -> UpdateUrgency.Critical
                else -> UpdateUrgency.Normal
            },
            page = pageOf(release),
        )
    }

    private fun pageOf(release: GitHubRelease) = "https://github.com/$repo/releases/tag/${release.tagName}"

    /** Whether [release] carries sets and has been out for long enough that no other is on its way. */
    private fun builtForOthers(release: GitHubRelease): Boolean {
        val out = runCatching { Instant.parse(release.publishedAt) }.getOrNull() ?: return false
        return release.assets.any { it.name.startsWith(INDEX_PREFIX) } && out.plus(BUILDS_COME_WITHIN) < clock()
    }

    /** Whether the project's published floor is above [running], read off the small file beside the releases. */
    suspend fun floorAbove(running: String): Boolean {
        val floor = channelMeta()?.mandatoryMinVersion?.removePrefix("v")?.takeIf { it.isNotBlank() } ?: return false
        return LauncherVersions.compare(running, floor) < 0
    }

    private suspend fun latestRelease(): GitHubRelease =
        json.decodeFromString(GitHubRelease.serializer(), text("$api/releases/latest"))

    /** One page of the newest releases, drafts left out. */
    internal suspend fun releasesPage(): List<GitHubRelease> =
        json.decodeFromString<List<GitHubRelease>>(text("$api/releases?per_page=$PAGE_SIZE")).filter { !it.draft }

    private suspend fun channelMeta(): UpdateChannelMeta? = soft("the update channel's floor") {
        json.decodeFromString(UpdateChannelMeta.serializer(), text("$raw/stable/meta/update-channel.json"))
    }

    private suspend fun manifestHighlights(release: GitHubRelease): String? = soft("the release manifest") {
        val asset = release.assets.firstOrNull { it.name == MANIFEST } ?: return@soft null
        json.decodeFromString(ReleaseManifest.serializer(), text(asset.browserDownloadUrl)).highlights?.takeIf { it.isNotBlank() }
    }

    /** The notes of release [tag] in the first of [languages] that has them, read off `stable`. */
    internal suspend fun localizedNotes(tag: String, languages: List<String>): String? {
        for (language in languages) localizedNotes(tag, language)?.let { return it }
        return null
    }

    private suspend fun localizedNotes(tag: String, locale: String): String? {
        val lang = locale.substringBefore('-').trim().lowercase()
        if (lang.isEmpty()) return null
        return soft("the $lang notes of $tag") {
            versionSection(text("$raw/stable/CHANGELOG_${lang.uppercase()}.md"), tag.removePrefix("v"))
        }
    }

    private suspend fun <T> soft(what: String, read: suspend () -> T?): T? = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.debug("Could not read {}", what, e)
        null
    }

    internal companion object {
        const val REPO = "Kitty-Hivens/Nexira"
        private const val PAGE_SIZE = 20
        private const val MANIFEST = "release-manifest.json"
        private const val INDEX_PREFIX = "release-index-"

        /** How long after a release a build of it may still be added. */
        private val BUILDS_COME_WITHIN = Duration.ofDays(2)

        private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

        /** The name of a release's index for [platform]. Its signature is the same name with `.sig`. */
        fun indexName(platform: String): String = "$INDEX_PREFIX$platform.json"

        /**
         * The body of one `## [version]` section, the header line left out. Matched with the closing bracket, so
         * `[2.4.0-beta]` never selects `[2.4.0-beta5]`, and ended at the next version header rather than any heading,
         * since a section's subheadings are its own and named differently in each language.
         */
        fun versionSection(markdown: String, version: String): String? {
            val header = "## [$version]"
            val start = markdown.indexOf(header)
            if (start == -1) return null
            return markdown.substring(start + header.length)
                .substringAfter('\n', "")
                .substringBefore("\n## [")
                .trim()
                .ifBlank { null }
        }

        /** Whether [release] declares itself critical: the bracketed marker, not the word in prose. */
        fun isCritical(release: GitHubRelease): Boolean =
            release.name?.contains(CRITICAL, ignoreCase = true) == true || release.body?.contains(CRITICAL, ignoreCase = true) == true

        /** The first critical release of [releases] newer than [running] and no newer than [target]. */
        fun criticalBetween(releases: List<GitHubRelease>, running: String, target: String): GitHubRelease? =
            releases.firstOrNull { it.between(running, target) && isCritical(it) }

        /**
         * The "What's Changed" sections of the releases newer than [running] up to [target], newest first by version,
         * neighbours whose notes are the same folded into one entry spanning them: consecutive nightlies carry the
         * development notes as they stood, and a reader twelve behind would read them twelve times.
         */
        fun stitchedChangelog(releases: List<GitHubRelease>, running: String, target: String): String =
            releases
                .filter { it.between(running, target) }
                .sortedWith { a, b -> LauncherVersions.compare(b.version, a.version) }
                .map { it.tagName to whatsChanged(it.body) }
                .filter { (_, section) -> section.isNotBlank() }
                .fold(mutableListOf<Pair<MutableList<String>, String>>()) { runs, (tag, section) ->
                    val last = runs.lastOrNull()
                    if (last != null && last.second == section) last.first += tag else runs += mutableListOf(tag) to section
                    runs
                }
                .joinToString("\n\n---\n\n") { (tags, section) ->
                    val span = if (tags.size == 1) tags.first() else "${tags.first()} .. ${tags.last()}"
                    "## $span\n\n$section"
                }

        /** The section between `## What's Changed` and the next heading or rule, empty where there is none. */
        fun whatsChanged(body: String?): String {
            if (body == null) return ""
            val start = body.indexOf(WHATS_CHANGED)
            if (start == -1) return ""
            return body.substring(start + WHATS_CHANGED.length).substringBefore("\n---").substringBefore("\n## ").trim()
        }

        private const val CRITICAL = "[CRITICAL]"
        private const val WHATS_CHANGED = "## What's Changed"

        private fun GitHubRelease.between(running: String, target: String): Boolean =
            LauncherVersions.compare(version, running) > 0 && LauncherVersions.compare(version, target) <= 0
    }
}

/** A release as GitHub's API lists it. */
@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    @SerialName("name") val name: String? = null,
    @SerialName("body") val body: String? = null,
    @SerialName("assets") val assets: List<GitHubAsset> = emptyList(),
    @SerialName("prerelease") val prerelease: Boolean = false,
    @SerialName("draft") val draft: Boolean = false,
    @SerialName("published_at") val publishedAt: String? = null,
) {
    /** The version the tag names, without its `v`. */
    val version: String get() = tagName.removePrefix("v")
}

/** One file of a release. */
@Serializable
data class GitHubAsset(
    @SerialName("name") val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    @SerialName("size") val size: Long = 0,
)
