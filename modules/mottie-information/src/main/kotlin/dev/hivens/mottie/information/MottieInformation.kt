package dev.hivens.mottie.information

import dev.hivens.app.information.api.AppInformation

/** Who Mottie is. Found by the contract through its registration as a service of [AppInformation]. */
class MottieInformation : AppInformation {
    /**
     * Nexira's for now and not Mottie's: the folder the application keeps its files in is named after it, and the
     * skins and the accounts in there are the ones of both launchers. What a person reads says Mottie by itself.
     */
    override val name: String = "Nexira"

    override val id: String = "dev.hivens.mottie"
    override val windowClass: String = "Mottie"
    override val icon: String = "mottie"
    override val desktopEntry: String = "mottie"
    override val version: String by lazy {
        checkNotNull(MottieInformation::class.java.getResourceAsStream("version.txt")) { "the build stamped no version" }.use { it.readBytes().decodeToString() }
    }
    override val upstream: String = "smartycraft"
    override val repository: String = "Kitty-Hivens/Nexira"
}
