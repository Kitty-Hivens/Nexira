package dev.hivens.launcher.instance

import dev.hivens.pack.scan.dependencyIssues
import dev.hivens.pack.scan.DependencyIssue
import dev.hivens.pack.scan.InstanceContentScanner
import dev.hivens.pack.content.ContentRef
import dev.hivens.launch.ContentAdvisory
import dev.hivens.launch.api.loader.LoaderMods
import java.nio.file.Path

/**
 * [ContentAdvisory] over what is actually in an instance's `mods/`: scans the folder, works out which requirements
 * nothing enabled meets, and writes the line for each.
 *
 * The sentence lives here rather than with the launch because it is about mods. It names the file that wants
 * something, what it wants, and whether the answer is that nothing provides it or that what is installed is the
 * wrong version.
 */
class ModAdvisory(
    /** What a loader makes of mods on a Minecraft version, asked at every launch. */
    private val modsFor: (loader: String?, mcVersion: String) -> LoaderMods,
    private val scanner: InstanceContentScanner = InstanceContentScanner(),
) : ContentAdvisory {

    override suspend fun warnings(clientDir: Path, loader: String, mcVersion: String): List<String> {
        val mods = modsFor(loader, mcVersion)
        return dependencyIssues(scanner.scanMods(clientDir), mods.manifests, mods.satisfies)
            .flatMap { (ref, issues) -> issues.map { describe(ref, it) } }
    }

    private fun describe(ref: ContentRef, issue: DependencyIssue): String {
        val req = issue.requirement
        val wanted = req.ranges.joinToString(" or ")
        return when (issue) {
            is DependencyIssue.Missing ->
                "mods/${ref.fileName} needs ${req.id}${if (wanted.isEmpty()) "" else " $wanted"}, which is not installed or is turned off"
            is DependencyIssue.WrongVersion ->
                "mods/${ref.fileName} needs ${req.id} $wanted, the installed one is ${issue.installed.joinToString(", ")}"
        }
    }
}
