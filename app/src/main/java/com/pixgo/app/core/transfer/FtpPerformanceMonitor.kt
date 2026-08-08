package com.pixgo.app.core.transfer

enum class FtpPerformanceIssue {
    NONE,
    WAITING_FOR_DATA,
    LOW_THROUGHPUT,
    UNSTABLE_THROUGHPUT,
    STALLED
}

internal data class FtpPerformanceSample(
    val instantSpeedBytesPerSecond: Long,
    val smoothedSpeedBytesPerSecond: Long,
    val averageSpeedBytesPerSecond: Long,
    val peakSpeedBytesPerSecond: Long,
    val stabilityPercent: Int,
    val stallMillis: Long,
    val lastByteProgressAt: Long,
    val speedSampleCount: Int,
    val issue: FtpPerformanceIssue
)

internal object FtpPerformanceMonitor {
    const val LOW_THROUGHPUT_BYTES_PER_SECOND = 4L * 1024L * 1024L
    const val STALL_WARNING_MILLIS = 3_000L

    private const val SMOOTHING_PREVIOUS_WEIGHT = 70L
    private const val SMOOTHING_CURRENT_WEIGHT = 30L
    private const val STALLED_SPEED_DECAY_PERCENT = 45L
    private const val IDLE_SPEED_DECAY_PERCENT = 82L
    private const val UNSTABLE_PERCENT = 55
    private const val MIN_BYTES_FOR_LOW_THROUGHPUT = 2L * 1024L * 1024L
    private const val MIN_ELAPSED_FOR_LOW_THROUGHPUT_MS = 2_500L

    fun sample(
        previous: FtpTransferStatus?,
        bytesReceived: Long,
        nowMillis: Long,
        startedAtMillis: Long
    ): FtpPerformanceSample {
        val previousBytes = previous?.bytesReceived ?: 0L
        val previousUpdatedAt = previous?.updatedAt ?: nowMillis
        val elapsedSinceLastUpdate = (nowMillis - previousUpdatedAt).coerceAtLeast(1L)
        val byteDelta = (bytesReceived - previousBytes).coerceAtLeast(0L)
        val instantSpeed = if (byteDelta > 0L) {
            (byteDelta * 1000L / elapsedSinceLastUpdate).coerceAtLeast(0L)
        } else {
            0L
        }

        val lastByteProgressAt = when {
            byteDelta > 0L -> nowMillis
            previous?.lastByteProgressAt != null && previous.lastByteProgressAt > 0L ->
                previous.lastByteProgressAt
            else -> nowMillis
        }
        val stallMillis = if (bytesReceived > 0L) {
            (nowMillis - lastByteProgressAt).coerceAtLeast(0L)
        } else {
            0L
        }

        val smoothedSpeed = smoothSpeed(
            previousSpeed = previous?.speedBytesPerSecond ?: 0L,
            instantSpeed = instantSpeed,
            stallMillis = stallMillis
        )
        val elapsedSinceStart = (nowMillis - startedAtMillis).coerceAtLeast(1L)
        val averageSpeed = if (bytesReceived > 0L) {
            (bytesReceived * 1000L / elapsedSinceStart).coerceAtLeast(0L)
        } else {
            0L
        }
        val peakSpeed = maxOf(previous?.peakSpeedBytesPerSecond ?: 0L, instantSpeed, smoothedSpeed)
        val sampleCount = (previous?.speedSampleCount ?: 0) + 1
        val stabilityPercent = calculateStabilityPercent(smoothedSpeed, averageSpeed, peakSpeed, stallMillis)
        val issue = classifyIssue(
            bytesReceived = bytesReceived,
            averageSpeed = averageSpeed,
            stabilityPercent = stabilityPercent,
            stallMillis = stallMillis,
            sampleCount = sampleCount,
            elapsedSinceStart = elapsedSinceStart
        )

        return FtpPerformanceSample(
            instantSpeedBytesPerSecond = instantSpeed,
            smoothedSpeedBytesPerSecond = smoothedSpeed,
            averageSpeedBytesPerSecond = averageSpeed,
            peakSpeedBytesPerSecond = peakSpeed,
            stabilityPercent = stabilityPercent,
            stallMillis = stallMillis,
            lastByteProgressAt = lastByteProgressAt,
            speedSampleCount = sampleCount,
            issue = issue
        )
    }

    private fun smoothSpeed(
        previousSpeed: Long,
        instantSpeed: Long,
        stallMillis: Long
    ): Long {
        if (instantSpeed > 0L && previousSpeed > 0L) {
            return (
                previousSpeed * SMOOTHING_PREVIOUS_WEIGHT +
                    instantSpeed * SMOOTHING_CURRENT_WEIGHT
                ) / 100L
        }
        if (instantSpeed > 0L) {
            return instantSpeed
        }
        if (previousSpeed <= 0L) {
            return 0L
        }
        val decayPercent = if (stallMillis >= STALL_WARNING_MILLIS) {
            STALLED_SPEED_DECAY_PERCENT
        } else {
            IDLE_SPEED_DECAY_PERCENT
        }
        return previousSpeed * decayPercent / 100L
    }

    private fun calculateStabilityPercent(
        smoothedSpeed: Long,
        averageSpeed: Long,
        peakSpeed: Long,
        stallMillis: Long
    ): Int {
        if (stallMillis >= STALL_WARNING_MILLIS) {
            return 0
        }
        val referenceSpeed = when {
            averageSpeed > 0L -> averageSpeed
            peakSpeed > 0L -> peakSpeed
            else -> return 100
        }
        if (smoothedSpeed <= 0L) {
            return if (referenceSpeed > 0L) 0 else 100
        }

        val smaller = minOf(smoothedSpeed, referenceSpeed)
        val larger = maxOf(smoothedSpeed, referenceSpeed).coerceAtLeast(1L)
        return (smaller * 100L / larger).toInt().coerceIn(0, 100)
    }

    private fun classifyIssue(
        bytesReceived: Long,
        averageSpeed: Long,
        stabilityPercent: Int,
        stallMillis: Long,
        sampleCount: Int,
        elapsedSinceStart: Long
    ): FtpPerformanceIssue {
        return when {
            bytesReceived <= 0L -> FtpPerformanceIssue.WAITING_FOR_DATA
            stallMillis >= STALL_WARNING_MILLIS -> FtpPerformanceIssue.STALLED
            averageSpeed in 1 until LOW_THROUGHPUT_BYTES_PER_SECOND &&
                bytesReceived >= MIN_BYTES_FOR_LOW_THROUGHPUT &&
                elapsedSinceStart >= MIN_ELAPSED_FOR_LOW_THROUGHPUT_MS ->
                FtpPerformanceIssue.LOW_THROUGHPUT
            sampleCount >= 4 && stabilityPercent < UNSTABLE_PERCENT ->
                FtpPerformanceIssue.UNSTABLE_THROUGHPUT
            else -> FtpPerformanceIssue.NONE
        }
    }
}
