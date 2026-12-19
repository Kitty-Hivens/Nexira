package dev.hivens.app.information

import dev.hivens.app.information.api.AppInformation

/**
 * Who Nexira is, the one place it is written.
 *
 * Found by the contract through its registration as a service of [AppInformation], which is why it
 * is a class with no arguments: the loader makes it, and nothing hands it anything.
 */
public class NexiraInformation : AppInformation {
    override val name: String = "Nexira"

    override val id: String = "dev.hivens.nexira"

    // The desktop entry's StartupWMClass, which a test of this module reads back from the file the
    // packaging installs rather than trusting this line to stay in step with it.
    override val windowClass: String = "Nexira"

    // The name the packaging installs the icon into hicolor under. A generic freedesktop name here was
    // what made the launcher's row in a volume panel a note glyph like any other player's.
    override val icon: String = "nexira"

    override val desktopEntry: String = "nexira"

    override val version: String by lazy {
        checkNotNull(NexiraInformation::class.java.getResourceAsStream("version.txt")) { "the build stamped no version" }.use { it.readBytes().decodeToString() }
    }

    override val committedAt: Long? by lazy {
        NexiraInformation::class.java.getResourceAsStream("committed-at.txt")?.use { it.readBytes().decodeToString().trim().toLongOrNull() }
    }

    // What the game is told this launcher is, and what the about page says it is an unofficial launcher for. The
    // server reads the brand, so the word is the service's own and not this launcher's.
    override val upstream: String = "smartycraft"

    override val repository: String = "Kitty-Hivens/Nexira"
}
