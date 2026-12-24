package dev.hivens.recovery.api

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import java.nio.file.Path

/**
 * The recovery API: what a module compiles against to draw the launcher that could not go on.
 *
 * The host reads [RecoveryKeys.Surface] before the boot, from the modules the application carries, and draws what it
 * answers in the window in place of the shell. Answered before the boot like the boot screen's, and for a harder
 * reason: this is the surface for a launcher whose modules are what failed, so only a module compiled into the
 * application can bring one. A jar is loaded later in the boot, which may be the boot that is not happening.
 */
object RecoveryApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.recovery"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.recoveryApi` Gradle property, which a test holds equal to this.
     *
     * 1.1: the launcher's mark and name, so a surface draws the whole window rather than the inside of a frame the
     * host drew around it, and an icon name beside what can be switched off and what can be reset.
     * 1.2: [RecoveryKeys.Restarts], which was a key of the widget kernel.
     */
    val VERSION: ApiVersion = ApiVersion(1, 2)
}

/** The key the host reads the recovery surface through, before the boot and at the app level. */
object RecoveryKeys {
    const val SURFACE_ID: String = "recovery.surface"
    const val RESTARTS_ID: String = "interface.restarts"

    /** What is drawn in the window in place of the shell. */
    val Surface: SourceKey<RecoverySurface> = SourceKey(SURFACE_ID, ScopeLevel.App)

    /**
     * How often the interface started over after a crash this run. A module that keeps what was shown can step it back off
     * what the interface may have crashed on before it is drawn again.
     */
    val Restarts: SourceKey<InterfaceRestarts> = SourceKey(RESTARTS_ID, ScopeLevel.App)
}

/** Why the launcher is here rather than in its shell. */
enum class RecoveryReason {
    /** The person asked for it, by the environment, by an argument, or by a marker a previous session left. */
    Asked,

    /** The boot threw before the shell could be built. */
    BootFailed,

    /** The interface crashed often enough that starting it again was given up on. */
    CrashLoop,
}

/**
 * A launcher in recovery: why, what went wrong where anything did, where its files are, and what may be done.
 *
 * Carried to the surface rather than looked up by it, because a recovery surface must hold no service: the services
 * are what a recovery distrusts, and on the worst path they do not exist at all.
 */
class Recovery(
    val reason: RecoveryReason,
    /** The launcher this is, for the surface to draw above everything else. */
    val identity: RecoveryIdentity,
    /** The last crash where one brought this on, null where the person simply asked. */
    val crash: Throwable?,
    val dataDir: Path,
    val logsDir: Path,
    val actions: RecoveryActions,
)

/** The launcher a recovery is drawn for: its [mark], line art in one colour, and its [name]. */
class RecoveryIdentity(val mark: Painter, val name: String)

/**
 * Something the person can start again without: a native integration, a part of the launcher, later a module.
 *
 * [name] is already in the person's words, because what is named belongs to whoever owns it and the words belong
 * there too. A surface draws the list it is given and invents no entry of its own.
 *
 * [icon] is a name out of the icon library, as plain a string as the words are, so that what a thing looks like
 * travels with it without this contract knowing what an icon is. A surface draws its own where there is none.
 */
class Switchable(val id: String, val name: String, val on: Boolean, val icon: String? = null)

/** A reset on offer: [name] what it is called and [body] what it says it will take, both in the person's words. */
class Reset(val id: String, val name: String, val body: String, val icon: String? = null)

/**
 * What a recovery may do. Every one of these works on files and nothing else, which is the whole point: it has to
 * work when the services it would otherwise ask are the reason anybody is here.
 *
 * A change takes effect from the next start, since what a launcher read at boot it keeps for the session.
 */
interface RecoveryActions {

    /** What may be switched off, in the order they are to be shown. */
    val switchable: List<Switchable>

    /** Switches [id] on or off, written at once so a launcher killed afterwards still starts without it. */
    fun switch(id: String, on: Boolean)

    /** The resets on offer, in the order they are to be shown. */
    val resets: List<Reset>

    /** Runs the reset [id] names. A surface asks twice before calling this, since nothing here comes back. */
    fun reset(id: String)

    /** Starts the launcher again, answering whether it could: false, and the person has to start it themselves. */
    fun proceed(): Boolean

    /** Closes the launcher. */
    fun quit()
}

/** What is drawn in the window when there is no shell to draw. */
interface RecoverySurface {
    /** Draws [recovery] filling the space it is given. */
    @Composable
    fun Draw(recovery: Recovery)
}
