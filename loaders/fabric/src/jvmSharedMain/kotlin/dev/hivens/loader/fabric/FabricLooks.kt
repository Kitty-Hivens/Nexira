package dev.hivens.loader.fabric

import dev.hivens.launch.api.loader.LoaderLook
import dev.hivens.launch.api.loader.MarkStroke

// The marks are the projects' own, and the colours are read off them by eye.

private val FABRIC_MARK: List<MarkStroke> = listOf(
    MarkStroke(
        "m820 761-85.6-87.6c-4.6-4.7-10.4-9.6-25.9 1-19.9 13.6-8.4 21.9-5.2 25.4 8.2 9 84.1 89 97.2 104 " +
            "2.5 2.8-20.3-22.5-6.5-39.7 5.4-7 18-12 26-3 6.5 7.3 10.7 18-3.4 29.7-24.7 20.4-102 82.4-127 103" +
            "-12.5 10.3-28.5 2.3-35.8-6-7.5-8.9-30.6-34.6-51.3-58.2-5.5-6.3-4.1-19.6 2.3-25 35-30.3 91.9-73.8 111.9-90.8",
        23f,
        listOf(0.08671f, 0f, 0f, 0.0867f, -49.8f, -56f),
    ),
)

private val QUILT_MARK: List<MarkStroke> = listOf(
    MarkStroke(
        "M442.5 233.9c0-6.4-5.2-11.6-11.6-11.6h-197c-6.4 0-11.6 5.2-11.6 11.6v197c0 6.4 5.2 11.6 11.6 11.6h197" +
            "c6.4 0 11.6-5.2 11.6-11.7v-197Z",
        65.6f,
        listOf(0.03053f, 0f, 0f, 0.03046f, -3.2f, -3.2f),
    ),
    MarkStroke(
        "M442.5 233.9c0-6.4-5.2-11.6-11.6-11.6h-197c-6.4 0-11.6 5.2-11.6 11.6v197c0 6.4 5.2 11.6 11.6 11.6h197" +
            "c6.4 0 11.6-5.2 11.6-11.7v-197Z",
        65.6f,
        listOf(0.03053f, 0f, 0f, 0.03046f, -3.2f, 7f),
    ),
    MarkStroke(
        "M442.5 233.9c0-6.4-5.2-11.6-11.6-11.6h-197c-6.4 0-11.6 5.2-11.6 11.6v197c0 6.4 5.2 11.6 11.6 11.6h197" +
            "c6.4 0 11.6-5.2 11.6-11.7v-197Z",
        65.6f,
        listOf(0.03053f, 0f, 0f, 0.03046f, 6.9f, -3.2f),
    ),
)

internal val FABRIC_LOOK = LoaderLook(0xFFDBD0B4, FABRIC_MARK)

internal val QUILT_LOOK = LoaderLook(0xFF9B6CE0, QUILT_MARK)
