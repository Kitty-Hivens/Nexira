package dev.hivens.activity

import dev.hivens.activity.api.ActivityAction
import dev.hivens.activity.api.ActivityApi
import dev.hivens.activity.api.ActivityKeys
import dev.hivens.activity.api.ActivitySource
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.TakenContributions
import dev.hivens.scope.CommandKey
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelContext
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.find
import dev.hivens.services.get
import org.slf4j.LoggerFactory

/**
 * What the launcher is doing, as one list. It knows no work of its own: every module that has some brings an
 * [ActivitySource], and this one reads them all. It draws nothing either.
 */
object ActivityModule : CompiledModule {
    override val id: String = ActivityApi.ID
    override val name: String = "activity.name"
    override val strings: ModuleStrings = ModuleStrings.resources(ActivityModule::class.java, ActivityApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(ActivityApi.ID to ActivityApi.VERSION)
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(ActivitySource::class.java)
    override val contributions: List<ModuleContribution> = listOf(ActivityKeysContribution)
}

object ActivityKeysContribution : KeyContribution {
    override val id: String = "activity.keys"
    override val label: String = "Activity"

    private val log = LoggerFactory.getLogger(ActivityModule::class.java)

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context -> ActivityBoard(context.coroutineScope) }
        keys.source(ActivityKeys.Feed, sample = { emptyList() }) { app ->
            val board = app.services.get<ActivityBoard>()
            app.services.find<TakenContributions>()?.let { taken ->
                ActivityFollower(taken.all, board, app.coroutineScope) { key -> app.find(key)?.state }.start()
            }
            flowSource(board.activities)
        }
        keys.command(ActivityKeys.Perform) { app ->
            val board = app.services.get<ActivityBoard>()
            command { request ->
                when (request.action) {
                    ActivityAction.Dismiss -> board.dismiss(request.key)
                    ActivityAction.Cancel -> app.run(board, request.key, request.action)
                }
            }
        }
        // The view on screen publishes both, see Selection.
        keys.owned(ActivityKeys.Selection) { null }
        keys.owned(ActivityKeys.ActOnSelection)
    }

    private fun LevelContext.run(board: ActivityBoard, key: String, action: ActivityAction) {
        val call = board.callOf(key, action)
        if (call == null) {
            // A control can outlive its work by the width of a frame.
            log.debug("{} asked of {}, which no longer offers it", action, key)
            return
        }
        val command = findCommand(CommandKey<String>(call.command))
        if (command == null) log.warn("{} of {} is '{}', which nothing answers", action, key, call.command) else command.run(call.argument)
    }
}
