package com.pixgo.app.core.logging

import android.content.Context
import android.util.Log
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.io.IOException
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LogManager @Inject constructor(context: Context) {

    private val logDir = File(context.applicationContext.filesDir, "logs")

    private val logFile by lazy {
        if (!logDir.exists()) {
            logDir.mkdirs()
        }
        File(logDir, "app.log")
    }

    private val rotatedLogFile by lazy {
        File(logFile.parentFile, "app.log.1")
    }

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())

    // 持久化的 BufferedWriter，避免每条日志都开关文件句柄
    @Volatile
    private var writer: BufferedWriter? = null

    enum class LogLevel {
        DEBUG, INFO, WARNING, ERROR, CRITICAL
    }

    fun debug(tag: String, message: String) = log(LogLevel.DEBUG, tag, message)
    fun info(tag: String, message: String) = log(LogLevel.INFO, tag, message)
    fun warning(tag: String, message: String) = log(LogLevel.WARNING, tag, message)
    fun error(tag: String, message: String) = log(LogLevel.ERROR, tag, message)
    fun critical(tag: String, message: String) = log(LogLevel.CRITICAL, tag, message)

    @Synchronized
    fun log(level: LogLevel, tag: String, message: String) {
        val timestamp = dateFormat.format(Date())
        val logLine = "[$timestamp] [${level.name}] $tag: $message"

        try {
            rotateIfNeeded()
            getOrCreateWriter().apply {
                write(logLine)
                write("\n")
                flush()
            }
        } catch (e: IOException) {
            Log.e("LogManager", "Failed to write log: ${e.message}")
        }

        when (level) {
            LogLevel.DEBUG -> Log.d(tag, message)
            LogLevel.INFO -> Log.i(tag, message)
            LogLevel.WARNING -> Log.w(tag, message)
            LogLevel.ERROR -> Log.e(tag, message)
            LogLevel.CRITICAL -> Log.e(tag, "[CRITICAL] $message")
        }
    }

    private fun getOrCreateWriter(): BufferedWriter {
        writer?.let { return it }
        val w = BufferedWriter(FileWriter(logFile, true))
        writer = w
        return w
    }

    private fun rotateIfNeeded() {
        try {
            if (!logFile.exists()) return
            if (logFile.length() < MAX_LOG_SIZE) return

            writer?.close()
            writer = null

            if (rotatedLogFile.exists()) {
                rotatedLogFile.delete()
            }
            logFile.renameTo(rotatedLogFile)
            logFile.createNewFile()
            Log.i("LogManager", "Log file rotated")
        } catch (e: Exception) {
            Log.e("LogManager", "Failed to rotate log: ${e.message}")
        }
    }

    @Synchronized
    fun getLogContent(): String {
        return try {
            writer?.flush()
            if (!logFile.exists()) {
                return if (rotatedLogFile.exists()) readTail(rotatedLogFile) else "No logs available."
            }
            val currentContent = readTail(logFile)
            if (rotatedLogFile.exists()) {
                val rotatedContent = readTail(rotatedLogFile)
                if (rotatedContent.isNotEmpty() && currentContent.isNotEmpty()) {
                    rotatedContent + "\n--- log rotated ---\n" + currentContent
                } else {
                    rotatedContent + currentContent
                }
            } else {
                currentContent
            }
        } catch (e: IOException) {
            "Failed to read logs: ${e.message}"
        }
    }

    private fun readTail(file: File): String {
        if (!file.exists() || file.length() == 0L) return ""
        if (file.length() <= MAX_READ_SIZE) return file.readText()
        try {
            RandomAccessFile(file, "r").use { raf ->
                val start = file.length() - MAX_READ_SIZE
                raf.seek(start)
                val bytes = ByteArray(MAX_READ_SIZE.toInt())
                val read = raf.read(bytes)
                if (read <= 0) return ""
                val text = String(bytes, 0, read, Charsets.UTF_8)
                val newlineIndex = text.indexOf('\n')
                return if (newlineIndex >= 0) text.substring(newlineIndex + 1) else text
            }
        } catch (e: Exception) {
            // 异常回退也需做大小检查，避免大日志文件 OOM
            return if (file.length() <= MAX_READ_SIZE) file.readText() else ""
        }
    }

    fun getLogFilePaths(): List<String> {
        val paths = mutableListOf<String>()
        if (logFile.exists()) paths.add(logFile.absolutePath)
        if (rotatedLogFile.exists()) paths.add(rotatedLogFile.absolutePath)
        return paths
    }

    @Synchronized
    fun clearLogs() {
        try {
            writer?.close()
            writer = null
            if (logFile.exists()) {
                logFile.writeText("")
            }
            if (rotatedLogFile.exists()) {
                rotatedLogFile.delete()
            }
            Log.i("LogManager", "Logs cleared")
        } catch (e: IOException) {
            Log.e("LogManager", "Failed to clear logs: ${e.message}")
        }
    }

    companion object {
        private const val MAX_LOG_SIZE = 5 * 1024 * 1024L
        private const val MAX_READ_SIZE = 1024 * 1024L
    }
}
