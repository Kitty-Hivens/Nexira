package dev.hivens.wardrobe

import java.nio.file.Path

/**
 * What the wardrobe needs of the application around it and does not own: where the clients of the game are, which the
 * game's own skins are read out of. Where none is offered there are no standard skins, and the rest goes on.
 */
interface WardrobeHost {
    /** The shared libraries a runtime is put into, with the client at `net/minecraft/minecraft/<version>`. */
    val libraries: Path

    /** The clients of the retired server path, for somebody who upgraded and has installed no pack since. */
    val retiredClients: Path?
}
