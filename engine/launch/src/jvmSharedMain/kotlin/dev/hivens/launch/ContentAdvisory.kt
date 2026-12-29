package dev.hivens.launch

import java.nio.file.Path

/**
 * What the content of an instance is missing, in lines a console can show.
 *
 * Read before a spawn and never acted on: the loader refuses such a pack minutes later with a crash that names the
 * mod only in its own report, if at all. Whoever reads the mods writes the sentence, because the sentence is about
 * mods rather than about launching, and a launch that knew how to phrase it would also have to know what a mod's
 * requirement looks like.
 *
 * Answers an empty list where nothing is wrong, and may throw: a folder that cannot be read is no reason to refuse
 * the launch, and the caller logs it and goes on.
 */
fun interface ContentAdvisory {
    /** Of the instance in [clientDir], which runs [loader] on [mcVersion]. */
    suspend fun warnings(clientDir: Path, loader: String, mcVersion: String): List<String>
}
