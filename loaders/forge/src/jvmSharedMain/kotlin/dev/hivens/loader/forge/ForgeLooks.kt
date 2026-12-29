package dev.hivens.loader.forge

import dev.hivens.launch.api.loader.LoaderLook
import dev.hivens.launch.api.loader.MarkStroke

// The marks are the projects' own, and the colours are read off them by eye.

private val FORGE_MARK: List<MarkStroke> = listOf(
    MarkStroke("M2 7.5h8v-2h12v2s-7 3.4-7 6 3.1 3.1 3.1 3.1l.9 3.9H5l1-4.1s3.8.1 4-2.9c.2-2.7-6.5-.7-8-6Z", 2f),
)

private val NEOFORGE_MARK: List<MarkStroke> = listOf(
    MarkStroke("m12 19.2v2m0-2v2", 2f),
    MarkStroke("m8.4 1.3c0.5 1.5 0.7 3 0.1 4.6-0.2 0.5-0.9 1.5-1.6 1.5m8.7-6.1c-0.5 1.5-0.7 3-0.1 4.6 0.2 0.6 0.9 1.5 1.6 1.5", 2f),
    MarkStroke("m3.6 15.8h-1.7m18.5 0h1.7", 2f),
    MarkStroke("m3.2 12.1h-1.7m19.3 0h1.8", 2f),
    MarkStroke("m8.1 12.7v1.6m7.8-1.6v1.6", 2f),
    MarkStroke("m10.8 18h1.2m0 1.2-1.2-1.2m2.4 0h-1.2m0 1.2 1.2-1.2", 2f),
    MarkStroke(
        "m4 9.7c-0.5 1.2-0.8 2.4-0.8 3.7 0 3.1 2.9 6.3 5.3 8.2 0.9 0.7 2.2 1.1 3.4 1.1m0.1-17.8c-1.1 0-2.1 0.2-3.2 0.7" +
            "m11.2 4.1c0.5 1.2 0.8 2.4 0.8 3.7 0 3.1-2.9 6.3-5.3 8.2-0.9 0.7-2.2 1.1-3.4 1.1m-0.1-17.8c1.1 0 2.1 0.2 3.2 0.7",
        2f,
    ),
    MarkStroke("m4 9.7c-0.2-1.8-0.3-3.7 0.5-5.5s2.2-2.6 3.9-3m11.6 8.5c0.2-1.9 0.3-3.7-0.5-5.5s-2.2-2.6-3.9-3", 2f),
    MarkStroke("m12 21.2-2.4 0.4m2.4-0.4 2.4 0.4", 2f),
)

internal val FORGE_LOOK = LoaderLook(0xFF6A8FD8, FORGE_MARK)

internal val NEOFORGE_LOOK = LoaderLook(0xFFF16436, NEOFORGE_MARK)
