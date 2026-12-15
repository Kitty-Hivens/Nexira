package dev.hivens.bench.wardrobe

import dev.hivens.miniapp.miniApp

/**
 * The wardrobe and the catalogue as they could be on a large window, in Material 3 Expressive whole, with the profile
 * as a card over them.
 *
 * ```
 * ./gradlew :dev-tools:wardrobe-bench:run
 * ```
 *
 * The skins, the capes and the accounts are the launcher's own on this machine, through the keys of their modules, and
 * what is done to them here is done: "put on" reaches the server. `NEXIRA_DATA_DIR` names another folder to try things
 * on. `--light` starts in the light scheme and `--open=browse` on the catalogue, whose packs are made up.
 */
fun main(args: Array<String>) {
    fun given(name: String) = args.firstOrNull { it.startsWith("--$name=") }?.substringAfter('=')
    backend().use { modules ->
        miniApp("Nexira wardrobe bench") {
            modules.Provide { BenchTheme(startLight = "--light" in args) { BenchShell(start = given("open") ?: "wardrobe") } }
        }
    }
}
