package dev.hivens.sky

import dev.hivens.module.api.ModuleStrings

/**
 * The sky's own words, keys into `i18n/nexira.sky/<tag>.properties`: the constellations' names, the Play and Install
 * labels. The sky's composables take a lookup from these keys to text, so the host answers them in the person's
 * language and nothing the sky shows is written into its code.
 */
object SkyWords {
    const val NAMESPACE: String = "nexira.sky"

    const val NAME: String = "sky.name"
    const val ARCA: String = "sky.arca"
    const val SPECULUM: String = "sky.speculum"
    const val INCUS: String = "sky.incus"
    const val PRAECO: String = "sky.praeco"
    const val PLAY: String = "sky.play"
    const val INSTALL: String = "sky.install"

    /** The words as the sky ships them, for a host to register or to read from. */
    fun shipped(): ModuleStrings = ModuleStrings.resources(SkyWords::class.java, NAMESPACE)
}
