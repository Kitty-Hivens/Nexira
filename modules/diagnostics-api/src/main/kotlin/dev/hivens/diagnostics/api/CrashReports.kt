package dev.hivens.diagnostics.api

import java.nio.file.Path
import java.util.ServiceLoader

/**
 * Writes down what an application died of. Found on the class path and not among the services, since the crash may come
 * before there are any.
 */
interface CrashReports {

    /** Writes [thrown], which [thread] threw, among the crash reports. Throws where the file cannot be written. */
    fun write(thrown: Throwable, thread: Thread = Thread.currentThread()): CrashReport

    companion object {

        /**
         * The provider on the class path, or null where the assembly brings none. Read it once while the process is
         * healthy: a dying one may not load a class any more.
         */
        val found: CrashReports? by lazy {
            ServiceLoader.load(CrashReports::class.java, CrashReports::class.java.classLoader).firstOrNull()
        }
    }
}

/**
 * A report written to [file]. [issueUrl] opens a new issue with it filled in. The address carries the report itself, so
 * whoever answers there has it as the page opens: open it only on the person's word.
 */
class CrashReport(val file: Path, val issueUrl: String)
