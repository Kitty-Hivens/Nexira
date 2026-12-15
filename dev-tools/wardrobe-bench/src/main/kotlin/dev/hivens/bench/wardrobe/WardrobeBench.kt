package dev.hivens.bench.wardrobe

import dev.hivens.miniapp.miniApp
import kotlin.io.path.Path

/**
 * The wardrobe and the catalogue as they could be on a large window, in Material 3 Expressive whole, with the profile
 * as a card over them.
 *
 * ```
 * ./gradlew :dev-tools:wardrobe-bench:run
 * ```
 *
 * It shows the skins of the launcher on this machine and only reads them. `--data=<folder>` names another data
 * folder, `--light` starts in the light scheme, `--open=browse` on the catalogue. The accounts, the balance and the
 * packs are made up.
 */
fun main(args: Array<String>) {
    fun given(name: String) = args.firstOrNull { it.startsWith("--$name=") }?.substringAfter('=')
    val looks = readLooks(Path(given("data") ?: System.getenv("NEXIRA_DATA_DIR") ?: "${System.getProperty("user.home")}/.local/share/nexira"))
    miniApp("Nexira wardrobe bench") {
        BenchTheme(startLight = "--light" in args) { BenchShell(looks, start = given("open") ?: "wardrobe") }
    }
}
