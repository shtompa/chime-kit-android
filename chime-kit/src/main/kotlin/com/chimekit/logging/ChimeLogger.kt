package com.chimekit.logging

/** Log verbosity levels supported by `chime-kit`. */
enum class ChimeLogLevel {
    VERBOSE,
    DEBUG,
    INFO,
    WARN,
    ERROR,
    OFF
}

/**
 * Optional host-app logger hook so release builds can route or suppress Chime SDK logs.
 */
fun interface ChimeLogger {
    fun log(level: ChimeLogLevel, tag: String, message: String)
}

internal object ChimeLoggerHolder {
    @Volatile
    var logger: ChimeLogger? = null

    @Volatile
    var minLevel: ChimeLogLevel = ChimeLogLevel.WARN
}
