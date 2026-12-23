package dev.hivens.notices

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.notices.api.NoticesApi
import dev.hivens.notices.api.NoticesKeys
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.widget.api.NoticeKeys
import kotlinx.coroutines.flow.MutableStateFlow

/** What was posted and what is still on the board. It draws nothing: a surface reads both through the notices API. */
object NoticesModule : CompiledModule {
    /** The history, under the data directory, where a launcher from before the module kept it. */
    const val HISTORY_FILE: String = "notifications.json"

    override val id: String = NoticesApi.ID
    override val name: String = "notices.name"
    override val strings: ModuleStrings = ModuleStrings.resources(NoticesModule::class.java, NoticesApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(NoticesApi.ID to NoticesApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(NoticesKeysContribution)
}

object NoticesKeysContribution : KeyContribution {
    override val id: String = "notices.keys"
    override val label: String = "Notices"

    override fun declare(keys: ModuleKeys) {
        keys.files(NoticesModule.HISTORY_FILE)
        keys.service(ScopeLevel.App) { context ->
            val files = context.services.find<HostFiles>()
            val file = files?.claimed(NoticesModule.HISTORY_FILE)
            NoticeHistory(file) { content -> if (files != null && file != null) files.write("the notices' history") { files.publish(file, content()) } }
        }
        keys.service(ScopeLevel.App) { context -> NoticeBoard(archive = context.services.get<NoticeHistory>()::record) }
        keys.service(ScopeLevel.App) { context -> KernelNotices(context.services.get<NoticeBoard>()) }

        keys.source(NoticesKeys.Board) { app -> flowSource(MutableStateFlow(app.services.get<NoticeBoard>())) }
        keys.source(NoticesKeys.History, sample = { emptyList() }) { app -> flowSource(app.services.get<NoticeHistory>().log) }
        keys.command(NoticesKeys.ClearHistory) { app ->
            val history = app.services.get<NoticeHistory>()
            command { history.clear() }
        }
        keys.command(NoticesKeys.DismissHistory) { app ->
            val history = app.services.get<NoticeHistory>()
            command { gone -> history.remove { it in gone } }
        }

        keys.command(NoticeKeys.Post) { app -> command(app.services.get<KernelNotices>()::post) }
        keys.command(NoticeKeys.Withdraw) { app -> command(app.services.get<KernelNotices>()::withdraw) }
        keys.command(KernelNotices.Run) { app -> command(app.services.get<KernelNotices>()::run) }
    }
}
