package dev.hivens.pack.mods

import dev.hivens.activity.api.ActivityKind
import dev.hivens.activity.api.ActivityPhase
import dev.hivens.activity.api.ActivityReport
import dev.hivens.activity.api.ActivitySource
import dev.hivens.scope.SourceKey

/** The batches of updates, as whatever keeps the list of what the launcher is doing is told of them. */
internal object FilesActivity : ActivitySource {
    override val id: String = "pack.mods.activities"
    override val label: String = "pack.mods.name"
    override val key: SourceKey<List<ActivityReport>> = SourceKey("pack.mods.activities")
}

/** A batch that lost a file did not succeed, however many landed. */
internal fun reportOf(packId: String, run: InstanceContentUpdater.Run): ActivityReport = ActivityReport(
    key = "content:$packId",
    kind = ActivityKind.Update,
    title = run.title,
    phase = when {
        !run.finished -> ActivityPhase.Running(run.done.toLong(), run.total.toLong(), run.current)
        run.failed.isEmpty() -> ActivityPhase.Succeeded
        else -> ActivityPhase.Failed(run.failed.joinToString())
    },
)
