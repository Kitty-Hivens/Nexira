package dev.hivens.notices.nx

import dev.hivens.notices.api.NoticeCall
import dev.hivens.scope.CommandKey
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelScope
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import org.slf4j.LoggerFactory

/** With [doNotDisturb] on, a notice does not show at once. It is posted and kept in the history all the same. */
@Serializable
internal data class NoticesNxSettings(val doNotDisturb: Boolean = false)

/**
 * The choice, in `settings/notices.nx.json`. Before this module kept it, the launcher did, in its one settings file. A
 * build from before the move still reads it there, so it is written there too, and what such a build chose is taken back.
 */
internal object NoticesNxSettingsDomain : SettingsDomain<NoticesNxSettings>("notices.nx", NoticesNxSettings.serializer()) {
    private const val LEGACY = "doNotDisturb"

    override fun defaults(): NoticesNxSettings = NoticesNxSettings()

    override fun imported(legacy: JsonObject, current: NoticesNxSettings?): NoticesNxSettings? =
        (legacy[LEGACY] as? JsonPrimitive)?.booleanOrNull?.let { (current ?: defaults()).copy(doNotDisturb = it) }

    override fun mirrored(value: NoticesNxSettings): Map<String, JsonElement> = mapOf(LEGACY to JsonPrimitive(value.doNotDisturb))
}

/** The module's own keys, in no API: the stack and the history share the choice through them. */
internal object NoticesNxKeys : KeyContribution {
    val Settings: SourceKey<NoticesNxSettings> = SourceKey("notices.nx.settings")
    val UpdateSettings: CommandKey<SettingsChange<NoticesNxSettings>> = CommandKey("notices.nx.settings.update")

    override val id: String = "notices.nx.keys"
    override val label: String = "Notices"

    override fun declare(keys: ModuleKeys) = keys.settings(NoticesNxSettingsDomain, Settings, UpdateSettings)
}

private val log = LoggerFactory.getLogger(NoticesNxModule::class.java)

/** Runs [call] from this level, or what it names for where nothing answers it. A button that did nothing after all is logged. */
internal fun LevelScope.runCall(call: NoticeCall) {
    val ran = generateSequence(call) { it.otherwise }.any(::ranHere)
    if (!ran) log.warn("A notice's button is '{}', which nothing answers here", call.command)
}

private fun LevelScope.ranHere(call: NoticeCall): Boolean {
    val level = declarationOf(call.command)?.level
    val argument = call.argument
    return when {
        level == null -> null
        argument == null -> findCommand(CommandKey<Unit>(call.command, level))?.run(Unit)
        else -> findCommand(CommandKey<String>(call.command, level))?.run(argument)
    } != null
}
