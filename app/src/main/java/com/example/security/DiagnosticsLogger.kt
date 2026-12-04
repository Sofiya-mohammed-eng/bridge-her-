package com.example.security

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DiagnosticLogEntry(
    val timestampIso: String,
    val screenName: String,
    val exceptionType: String,
    val shortStack: String
)

object DiagnosticsLogger {
    private const val LOG_FILE_NAME = "safeher_diagnostics.json"
    private const val MAX_LOGS = 20

    fun logError(context: Context, screenName: String, throwable: Throwable) {
        runCatching {
            val appContext = context.applicationContext ?: context
            val file = File(appContext.filesDir, LOG_FILE_NAME)
            val entries = readLogsFromFile(file).toMutableList()

            val timestampIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
            val exceptionType = throwable::class.java.simpleName.ifBlank { "Exception" }
            val stackTraceStr = throwable.stackTrace.take(4)
                .joinToString(" <- ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }

            val entry = DiagnosticLogEntry(
                timestampIso = timestampIso,
                screenName = screenName.ifBlank { "General" },
                exceptionType = exceptionType,
                shortStack = stackTraceStr.ifBlank { throwable.message ?: "Unknown error" }
            )

            entries.add(0, entry)
            if (entries.size > MAX_LOGS) {
                entries.subList(MAX_LOGS, entries.size).clear()
            }

            val jsonArray = JSONArray()
            entries.forEach { e ->
                val obj = JSONObject().apply {
                    put("timestampIso", e.timestampIso)
                    put("screenName", e.screenName)
                    put("exceptionType", e.exceptionType)
                    put("shortStack", e.shortStack)
                }
                jsonArray.put(obj)
            }
            file.writeText(jsonArray.toString(), Charsets.UTF_8)
        }
    }

    fun getLogs(context: Context): List<DiagnosticLogEntry> {
        return runCatching {
            val appContext = context.applicationContext ?: context
            val file = File(appContext.filesDir, LOG_FILE_NAME)
            readLogsFromFile(file)
        }.getOrDefault(emptyList())
    }

    fun clearLogs(context: Context) {
        runCatching {
            val appContext = context.applicationContext ?: context
            val file = File(appContext.filesDir, LOG_FILE_NAME)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private fun readLogsFromFile(file: File): List<DiagnosticLogEntry> {
        if (!file.exists()) return emptyList()
        val text = file.readText(Charsets.UTF_8)
        if (text.isBlank()) return emptyList()
        val jsonArray = JSONArray(text)
        val list = mutableListOf<DiagnosticLogEntry>()
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.optJSONObject(i) ?: continue
            list.add(
                DiagnosticLogEntry(
                    timestampIso = obj.optString("timestampIso", ""),
                    screenName = obj.optString("screenName", "General"),
                    exceptionType = obj.optString("exceptionType", "Exception"),
                    shortStack = obj.optString("shortStack", "")
                )
            )
        }
        return list
    }
}
