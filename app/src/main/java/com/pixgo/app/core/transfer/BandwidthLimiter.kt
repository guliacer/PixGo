package com.pixgo.app.core.transfer

import com.pixgo.app.core.logging.AppLogger
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext
import kotlin.math.min

class BandwidthLimiter(
    private val appLogger: AppLogger,
    initialMaxBytesPerSecond: Long = 0
) {

    private val tokens = AtomicLong(0)
    private val lastRefillTimeNanos = AtomicLong(System.nanoTime())
    private val maxBytesPerSecond = AtomicLong(initialMaxBytesPerSecond)

    fun setMaxBandwidth(bytesPerSecond: Long) {
        maxBytesPerSecond.set(bytesPerSecond)
        val label = when {
            bytesPerSecond <= 0L -> "unlimited"
            bytesPerSecond >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB/s", bytesPerSecond / 1024f / 1024f)
            bytesPerSecond >= 1024L -> String.format(Locale.US, "%.1f KB/s", bytesPerSecond / 1024f)
            else -> "$bytesPerSecond B/s"
        }
        appLogger.debug("BandwidthLimiter", "Setting max bandwidth to $label")
    }

    suspend fun acquire(bytes: Int) {
        val limit = maxBytesPerSecond.get()
        if (limit <= 0) return

        refillTokens(limit)

        var remaining = bytes.toLong()
        while (remaining > 0) {
            val available = tokens.get()
            val toConsume = min(remaining, available)

            if (toConsume > 0 && tokens.compareAndSet(available, available - toConsume)) {
                remaining -= toConsume
            }

            if (remaining > 0) {
                val currentLimit = maxBytesPerSecond.get()
                if (currentLimit <= 0) return
                refillTokens(currentLimit)
                if (tokens.get() <= 0) {
                    val sleepTimeMs = (remaining * 1000L) / currentLimit
                    if (sleepTimeMs > 0) {
                        delay(sleepTimeMs.coerceAtMost(1000L))
                    }
                    refillTokens(currentLimit)
                }
            }
        }
    }

    fun acquireBlocking(bytes: Int) {
        val limit = maxBytesPerSecond.get()
        if (limit <= 0) return

        refillTokens(limit)

        var remaining = bytes.toLong()
        while (remaining > 0) {
            val available = tokens.get()
            val toConsume = min(remaining, available)

            if (toConsume > 0 && tokens.compareAndSet(available, available - toConsume)) {
                remaining -= toConsume
            }

            if (remaining > 0) {
                val currentLimit = maxBytesPerSecond.get()
                if (currentLimit <= 0) return
                refillTokens(currentLimit)
                if (tokens.get() <= 0) {
                    val sleepTimeNanos = (remaining * 1_000_000_000L) / currentLimit
                    try {
                        val sleepMs = sleepTimeNanos / 1_000_000
                        val sleepNs = (sleepTimeNanos % 1_000_000).toInt()
                        Thread.sleep(sleepMs, sleepNs)
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return
                    }
                    refillTokens(currentLimit)
                }
            }
        }
    }

    private fun refillTokens(limit: Long) {
        val now = System.nanoTime()
        val last = lastRefillTimeNanos.get()
        val elapsed = now - last

        if (elapsed > 0 && lastRefillTimeNanos.compareAndSet(last, now)) {
            val newTokens = (elapsed * limit) / 1_000_000_000L
            if (newTokens > 0) {
                var current: Long
                do {
                    current = tokens.get()
                    val updated = min(current + newTokens, limit)
                } while (!tokens.compareAndSet(current, updated))
            }
        }
    }

}
