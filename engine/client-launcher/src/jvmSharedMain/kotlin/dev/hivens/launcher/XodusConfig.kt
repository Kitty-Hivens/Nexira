package dev.hivens.launcher

import jetbrains.exodus.env.EnvironmentConfig

/**
 * What the page cache of Xodus may hold, in bytes.
 *
 * Left unset it is half of the maximum heap, which the launcher does not cap on Linux, so it came to gigabytes. Every environment in the process draws on one cache, and the first one opened sets its size, so there is one
 * number for all of them. Measured on a registry of 15 MB and caches of 150 MB: keys read again come back in 9 ms at
 * 32 MB, in 6 without a bound and in 38 at 8 MB.
 */
internal const val XODUS_CACHE_BYTES: Long = 32L * 1024 * 1024

/**
 * The configuration every Xodus environment of the launcher starts from.
 *
 * Management is off: Xodus registers a reflection-only Standard MBean nothing here reads, and a class path shrinker
 * that strips the interface it is looked up by makes the registration throw before the shell starts.
 */
internal fun xodusConfig(): EnvironmentConfig = EnvironmentConfig()
    .setManagementEnabled(false)
    .setMemoryUsage(XODUS_CACHE_BYTES)
