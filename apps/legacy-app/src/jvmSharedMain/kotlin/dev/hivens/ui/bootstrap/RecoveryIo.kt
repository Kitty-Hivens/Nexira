package dev.hivens.ui.bootstrap

import dev.hivens.files.AtomicFiles
import dev.hivens.files.readUtf8
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.nio.file.Files
import java.nio.file.Path
import dev.hivens.launcher.SettingsService
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.settings.files.SettingsDomainFiles

/**
 * Minimal, service-free read/modify/write of the launcher's on-disk state for the
 * recovery surface -- which must not depend on SettingsService/ThemeManager/the
 * widget kernel, since those are exactly what a recovery boot distrusts. Every
 * read falls back rather than throws on a file it cannot parse. Every write preserves
 * keys it does not touch, so a recovery edit never clobbers unrelated settings.
 */
object RecoveryIo {

    // Customization leaf files, each of which its owner re-seeds when absent
    // (ThemeManager, the backgrounds module, ConsoleSettings, CustomizationManager).
    // Kept as literals mirroring those owners -- they are not Storage constants
    // there.
    //
    // customization.json belongs here and was missing: it holds the accent that
    // re-seeds the entire generated palette, and the rail settings that can leave
    // the navigation with no visible selection at all. Both are set from a panel
    // reachable only by a keyboard chord, so this surface was the one way back
    // from them and did not take it.
    private val CUSTOMIZATION_FILES =
        listOf("themes.json", "background.json", "console.json", "customization.json")

    // The theme a person chose is kept apart from the theme file now, as the themes
    // module's settings, so a reset of the look takes that file too. Without it the
    // reset kept the choice of a theme it had just removed. The dark flag and the
    // mode come back from what the old settings file holds of them, as they stayed
    // before the choice moved.
    internal val THEME_CHOICE_FILE = SettingsDomainFiles.DIRECTORY + "/themes.json"

    // The look manager's choice of pack and of a provider per axis, the look's own
    // settings, for the same reason: a reset of the appearance that kept it would open
    // on the look it was meant to undo.
    internal val LOOK_CHOICE_FILE = SettingsDomainFiles.DIRECTORY + "/look.json"

    // Not one of the above, and not a reset the appearance button is allowed to
    // make: this file is what the user typed into their widgets, and nothing else
    // holds a copy of it.
    private const val WIDGET_STATE_FILE = "widget-state.json"

    private val pretty = Json { prettyPrint = true }

    /**
     * Whether this process has deleted state files out from under its own
     * in-memory copies of them.
     *
     * The resets below run while the launcher is up, holding stores loaded from
     * the very files being deleted. Their shutdown hooks then wrote those copies
     * straight back, so a reset survived exactly as long as it took to relaunch
     * and the next boot loaded the same broken state -- which is the whole of
     * what these buttons are for.
     *
     * Once set it stays set: after a reset nothing in memory is authoritative
     * any more, and the surface that offers these buttons relaunches anyway.
     */
    @Volatile
    var stateWasReset: Boolean = false
        private set

    // -- module registry --------------------------------------------------

    fun readDisabledModules(dataDir: Path): Set<String> = runCatching {
        val root = settingsRoot(dataDir) ?: return emptySet()
        (root["disabledModules"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            ?.toSet()
            ?: emptySet()
    }.getOrDefault(emptySet())

    /** Read-modify-write settings.json, replacing only `disabledModules`. */
    fun writeDisabledModules(dataDir: Path, disabled: Set<String>) {
        val root = settingsRoot(dataDir) ?: JsonObject(emptyMap())
        writeSettings(dataDir, JsonObject(root + ("disabledModules" to modulesArray(disabled))))
    }

    // -- resets -----------------------------------------------------------

    /**
     * Delete the person's own interface, so the next boot draws the standard one and updates replace it again. The
     * interface of a launcher from before it was a document is not read any more and is left where it is.
     */
    fun resetLayout(dataDir: Path) {
        stateWasReset = true
        deleteQuietly(dataDir.resolve(DocumentStore.FILE))
    }

    /** Delete theme / background / console / the look's choice so each re-seeds its default. */
    fun resetCustomization(dataDir: Path) {
        stateWasReset = true
        CUSTOMIZATION_FILES.forEach { deleteQuietly(dataDir.resolve(it)) }
        deleteQuietly(dataDir.resolve(THEME_CHOICE_FILE))
        deleteQuietly(dataDir.resolve(LOOK_CHOICE_FILE))
    }

    /**
     * Delete the per-instance widget state: scratchpad bodies, checklist items,
     * whatever else a widget kept for the user.
     *
     * Its own reset rather than part of [resetCustomization], because none of that
     * is appearance and none of it exists anywhere else. It is offered at all
     * because a widget that chokes on its own stored entry has no other way out --
     * [dev.hivens.ui.widgets.state.WidgetStateStore] already survives a corrupt FILE by
     * starting empty, so the whole-store case never needed a button.
     */
    fun resetWidgetState(dataDir: Path) {
        stateWasReset = true
        deleteQuietly(dataDir.resolve(WIDGET_STATE_FILE))
    }

    /**
     * Reset settings to defaults while KEEPING `disabledModules` -- else the reset
     * re-enables the very module the user disabled to recover, re-breaking the next
     * boot. Missing keys decode to their defaults, so an all-but-modules object is
     * a full reset.
     *
     * "Defaults" means what a fresh install gets, [FirstRunDefaults] included: a
     * reset is someone starting over, and dropping them into English on a light
     * desktop is not where a first launch would have put them either.
     *
     * The modules' own settings go with it, every domain's file under
     * [SettingsDomainFiles.DIRECTORY], and each domain then gets what a first launch gives
     * it, the language the machine speaks among them.
     */
    fun resetSettings(dataDir: Path) {
        stateWasReset = true
        val keep = readDisabledModules(dataDir)
        writeSettings(
            dataDir,
            if (keep.isEmpty()) JsonObject(emptyMap()) else JsonObject(mapOf("disabledModules" to modulesArray(keep))),
        )
        val _ = runCatching {
            Files.newDirectoryStream(dataDir.resolve(SettingsDomainFiles.DIRECTORY), "*.json").use { files -> files.forEach(::deleteQuietly) }
        }
        val _ = runCatching { FirstRunDefaults.seedDomains(dataDir) }
    }

    /**
     * Clears the reset latch. Internal for unit tests only.
     *
     * [stateWasReset] is process-global and deliberately one-way, so a single
     * test that calls a reset would otherwise silence every store's writes for
     * the rest of the fork and fail unrelated tests.
     */
    internal fun resetForTests() {
        stateWasReset = false
    }

    // -- helpers ----------------------------------------------------------

    private fun modulesArray(ids: Set<String>) = JsonArray(ids.sorted().map { JsonPrimitive(it) })

    private fun settingsRoot(dataDir: Path): JsonObject? = runCatching {
        val file = dataDir.resolve(SettingsService.FILE)
        if (!Files.isRegularFile(file)) null
        else Json.parseToJsonElement(readUtf8(file)).jsonObject
    }.getOrNull()

    private fun writeSettings(dataDir: Path, root: JsonObject) {
        val _ = runCatching {
            AtomicFiles.writeString(dataDir.resolve(SettingsService.FILE), pretty.encodeToString(JsonObject.serializer(), root))
        }
    }

    private fun deleteQuietly(path: Path) {
        val _ = runCatching { Files.deleteIfExists(path) }
    }
}
