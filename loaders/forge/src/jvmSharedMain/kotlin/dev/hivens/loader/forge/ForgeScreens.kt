package dev.hivens.loader.forge

import dev.hivens.launch.api.loader.ScreenSwitch

/** The screen of NeoForge and of Forge from 1.20. The file is read before anything else and no property overrides it. */
internal val EARLY_WINDOW: ScreenSwitch = ScreenSwitch.TomlKey("config/fml.toml", "earlyWindowControl")

/** The older screen of Forge, from 1.13 to 1.16. */
internal val EARLY_PROGRESS: ScreenSwitch = ScreenSwitch.JvmArgument("-Dfml.earlyprogresswindow=false")

/** The library [EARLY_WINDOW] is drawn by, NeoForge's and Forge's. */
internal val EARLY_DISPLAY: Set<String> = setOf("net.neoforged.fancymodloader:earlydisplay", "net.minecraftforge:fmlearlydisplay")
