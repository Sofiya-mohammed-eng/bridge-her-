package com.example.security

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LocalCrashReport(
    val timestampIso: String,
    val exceptionType: String,
    val summary: String
)

/**
 * Local-only CrashGuard handler that records a sanitized crash summary inside
 * `filesDir/safeher_last_crash.txt` (zero PII, zero message text, zero network)
 * and surfaces a recovery notice on next launch.
 */
object CrashGuardHandler {

    private const val CRASH_FILE_NAME = "safeher_last_crash.txt"

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        val appContext = context.applicationContext ?: context
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                writeCrashSummary(appContext.filesDir, thread.name, throwable)
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
        installed = true
    }

    internal fun writeCrashSummary(
        filesDir: File,
        threadName: String,
        throwable: Throwable
    ) {
        val timestampIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
        val exceptionType = throwable::class.java.simpleName.ifBlank { "Exception" }
        val rootCause = generateSequence(throwable) { it.cause }.lastOrNull()
        val causeSuffix = if (rootCause != null && rootCause !== throwable) {
            " -> ${rootCause::class.java.simpleName.ifBlank { "Cause" }}"
        } else {
            ""
        }
        val sanitizedMsg = sanitizeMessage(throwable.message.orEmpty())
        val topFrames = throwable.stackTrace
            .take(5)
            .joinToString(" <- ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
        val content = buildString {
            appendLine("TIMESTAMP=$timestampIso")
            appendLine("THREAD=${threadName.take(40)}")
            appendLine("TYPE=$exceptionType$causeSuffix")
            appendLine("SUMMARY=$sanitizedMsg | $topFrames")
        }
        if (!filesDir.exists()) {
            filesDir.mkdirs()
        }
        File(filesDir, CRASH_FILE_NAME).writeText(content, Charsets.UTF_8)
    }

    fun readPendingCrash(context: Context): LocalCrashReport? {
        return runCatching {
            val appContext = context.applicationContext ?: context
            readPendingCrashFromDir(appContext.filesDir)
        }.getOrNull()
    }

    internal fun readPendingCrashFromDir(filesDir: File): LocalCrashReport? {
        val file = File(filesDir, CRASH_FILE_NAME)
        if (!file.exists()) return null
        val lines = file.readLines(Charsets.UTF_8)
        if (lines.isEmpty()) return null
        var ts = ""
        var type = "UnexpectedError"
        var summary = ""
        for (line in lines) {
            when {
                line.startsWith("TIMESTAMP=") -> ts = line.removePrefix("TIMESTAMP=")
                line.startsWith("TYPE=") -> type = line.removePrefix("TYPE=")
                line.startsWith("SUMMARY=") -> summary = line.removePrefix("SUMMARY=")
            }
        }
        return LocalCrashReport(ts, type, summary)
    }

    fun clearPendingCrash(context: Context) {
        runCatching {
            clearPendingCrashInDir(context.applicationContext.filesDir)
        }
    }

    internal fun clearPendingCrashInDir(filesDir: File) {
        val file = File(filesDir, CRASH_FILE_NAME)
        if (file.exists()) {
            file.delete()
        }
    }

    private fun sanitizeMessage(raw: String): String {
        // Strip quoted strings or long content to avoid leaking private chat/URI text in crash log
        return raw
            .replace(Regex("\"[^\"]*\""), "\"[redacted]\"")
            .replace(Regex("'[^']*'"), "'[redacted]'")
            .replace(Regex("\\d{4,}"), "[num]")
            .take(160)
            .ifBlank { "Unexpected failure inside local component" }
    }
}
