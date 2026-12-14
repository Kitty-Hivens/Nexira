package dev.hivens.ui.diag

import dev.hivens.app.information.api.AppInformation
import dev.hivens.launcher.CrashReporter
import dev.hivens.launcher.SettingsService
import dev.hivens.launcher.diag.IssueReporter
import dev.hivens.libnotify.Notification
import dev.hivens.libnotify.NotificationAction
import dev.hivens.libnotify.NotificationEvent
import dev.hivens.libnotify.Notifier
import dev.hivens.libnotify.NotifierConfig
import dev.hivens.libnotify.Urgency
import dev.hivens.opener.api.Opener
import dev.hivens.ui.i18n.NexiraStrings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * What the person is told when the launcher is over and there is no window to tell them in: a notification on
 * their own desktop, naming where the report is and offering to open it or to report it.
 *
 * It replaces a Swing dialog. That dialog needed AWT up, which is the one thing a launcher that could not open a
 * window may not have, it spoke English to everybody, and it held the process open for as long as nobody pressed
 * anything. The notification needs no window of ours, speaks the system's language, and goes away on its own.
 *
 * **Posted and waited for, deliberately.** libnotify's own contract says the post waits for the service to answer,
 * which is why the caller is about to exit rather than already gone: posting on a thread and leaving would leave
 * the banner unborn. The wait for a press is bounded, so an unanswered notice costs a few seconds and not the
 * session. Nothing here is offered where the launcher was started by another one that is watching it, because that
 * one is already counting and the person has no part in it.
 *
 * Everything degrades rather than throws: a desktop with no notification service shows nothing, which is the same
 * outcome the dialog had on a machine with no display, and the report is on disk either way.
 */
object CrashNotice {

    private val log = LoggerFactory.getLogger("CrashNotice")

    /**
     * The language the person reads the launcher in, out of the settings file itself.
     *
     * Not the system's: somebody whose desktop is English and whose launcher is Russian is told in Russian
     * everywhere else, and the one message they get at the worst moment should not be the exception. No service
     * reads it here, because on this path there are none, which is the same reason recovery reads that file by
     * hand. The system's language where the file cannot be read, which is where a first run would have started.
     */
    private fun language(dataDir: Path?): String {
        val chosen = dataDir?.let { dir ->
            runCatching {
                val file = dir.resolve(SettingsService.FILE)
                if (!Files.isRegularFile(file)) null
                else (Json.parseToJsonElement(Files.readString(file)).jsonObject["locale"] as? JsonPrimitive)?.contentOrNull
            }.getOrNull()
        }
        return chosen?.takeIf { it.isNotBlank() } ?: Locale.getDefault().language
    }

    /** How long a press is waited for before the launcher goes. */
    private const val WAIT_SECONDS = 20L

    private const val OPEN_FOLDER = "folder"
    private const val REPORT = "report"

    fun show(report: CrashReporter.CrashReport, reportFile: File, dataDir: Path? = null) {
        val words = runCatching {
            NexiraStrings.translator(language(dataDir)).strings(NexiraStrings.NAMESPACE)
        }.getOrNull()
        fun text(key: String, fallback: String, vararg args: Any?): String =
            words?.takeIf { it.has(key) }?.text(key, *args) ?: fallback

        val notifier = runCatching {
            Notifier.create(
                NotifierConfig(
                    appName = AppInformation.found.name,
                    appId = AppInformation.found.desktopEntry.removeSuffix(".desktop"),
                ),
            )
        }.onFailure { log.info("The desktop could not be told the launcher crashed: {}", it.toString()) }.getOrNull()

        if (notifier == null) {
            log.warn("No notification service, so nothing told the person. The report is at {}", reportFile.absolutePath)
            return
        }

        val pressed = CountDownLatch(1)
        val subscription = runCatching {
            notifier.onEvent { event ->
                when (event) {
                    is NotificationEvent.ActionInvoked -> {
                        when (event.actionId) {
                            OPEN_FOLDER -> Opener.found?.open(reportFile.parentFile.toPath())
                            REPORT -> Opener.found?.open(IssueReporter.crashIssueUrl(report))
                        }
                        pressed.countDown()
                    }
                    is NotificationEvent.Dismissed -> pressed.countDown()
                    else -> Unit
                }
            }
        }.getOrNull()

        val posted = runCatching {
            notifier.notify(
                Notification(
                    title = text("crashNoticeTitle", "The launcher stopped"),
                    body = text("crashNoticeBody", "The report is here: ${reportFile.absolutePath}", reportFile.absolutePath),
                    urgency = Urgency.CRITICAL,
                    actions = listOf(
                        NotificationAction(id = OPEN_FOLDER, label = text("crashNoticeOpenFolder", "Open the folder")),
                        NotificationAction(id = REPORT, label = text("crashNoticeReport", "Report it")),
                    ),
                    tag = "crash",
                ),
            )
        }.getOrNull()

        if (posted == null) {
            log.warn("The notification was refused, so nothing told the person. The report is at {}", reportFile.absolutePath)
        } else {
            // Waited for on purpose: a press opens something, and opening it needs this process to still be here.
            val _ = runCatching { pressed.await(WAIT_SECONDS, TimeUnit.SECONDS) }
        }
        val _ = runCatching { subscription?.close() }
        val _ = runCatching { notifier.close() }
    }
}
