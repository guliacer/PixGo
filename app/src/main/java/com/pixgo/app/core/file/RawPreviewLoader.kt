package com.pixgo.app.core.file

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import com.pixgo.app.core.logging.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

class RawPreviewLoader(
    private val context: Context,
    private val appLogger: AppLogger
) {

    companion object {
        private const val BUFFER_SIZE = 64 * 1024
        private const val OVERLAP = 4
        private const val MAX_PREVIEW_SIZE = 4096
        private const val MIN_PREVIEW_DIMENSION = 320
        private const val MAX_SEARCH_BYTES = 16 * 1024 * 1024
    }

    suspend fun extractEmbeddedPreview(inputStream: InputStream): Bitmap? {
        return withContext(Dispatchers.IO) {
            try {
                val startTime = System.currentTimeMillis()
                val result = streamSearchJpeg(inputStream)
                val elapsedMs = System.currentTimeMillis() - startTime
                if (result != null) {
                    appLogger.info(
                        "RawPreviewLoader",
                        "Successfully extracted RAW preview: ${result.width}x${result.height} in ${elapsedMs}ms"
                    )
                } else {
                    appLogger.warning("RawPreviewLoader", "No embedded preview found in RAW file (searched for ${elapsedMs}ms)")
                }
                result
            } catch (e: Exception) {
                appLogger.error("RawPreviewLoader", "Failed to extract preview: ${e.message}")
                null
            } finally {
                runCatching { inputStream.close() }
            }
        }
    }

    suspend fun loadPreview(uri: Uri): Bitmap? {
        return withContext(Dispatchers.IO) {
            try {
                try {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        val srcWidth = info.size.width
                        val srcHeight = info.size.height
                        if (srcWidth > 0 && srcHeight > 0) {
                            val maxEdge = maxOf(srcWidth, srcHeight)
                            if (maxEdge > MAX_PREVIEW_SIZE) {
                                val ratio = MAX_PREVIEW_SIZE.toFloat() / maxEdge
                                decoder.setTargetSize(
                                    (srcWidth * ratio).toInt().coerceAtLeast(1),
                                    (srcHeight * ratio).toInt().coerceAtLeast(1)
                                )
                            }
                        }
                    }
                    appLogger.info("RawPreviewLoader", "Loaded RAW preview via ImageDecoder: ${bitmap.width}x${bitmap.height}")
                    return@withContext bitmap
                } catch (e: Exception) {
                    appLogger.debug("RawPreviewLoader", "ImageDecoder failed for RAW, trying embedded preview extraction: ${e.message}")
                }

                context.contentResolver.openInputStream(uri)?.use { stream ->
                    extractEmbeddedPreview(stream)
                }
            } catch (e: Exception) {
                appLogger.error("RawPreviewLoader", "Failed to load preview: ${e.message}")
                null
            }
        }
    }

    private fun streamSearchJpeg(inputStream: InputStream): Bitmap? {
        var carryOver = ByteArray(0)
        var jpegStartFound = false
        var jpegBuffer = ByteArrayOutputStream(BUFFER_SIZE)
        var searchOffset = 0
        val buffer = ByteArray(BUFFER_SIZE)
        var totalBytesRead = 0L
        var jpegCount = 0

        while (true) {
            val bytesRead = inputStream.read(buffer)
            if (bytesRead <= 0) break

            totalBytesRead += bytesRead


            if (totalBytesRead > MAX_SEARCH_BYTES) {
                appLogger.debug("RawPreviewLoader", "Reached max search limit (${MAX_SEARCH_BYTES / 1024 / 1024}MB), stopping")
                break
            }

            val window = carryOver + buffer.copyOfRange(0, bytesRead)

            if (!jpegStartFound) {
                val startIndex = findJpegStartIndex(window, searchOffset)
                if (startIndex >= 0) {
                    jpegStartFound = true
                    jpegCount++
                    jpegBuffer = ByteArrayOutputStream(BUFFER_SIZE)
                    jpegBuffer.write(window, startIndex, window.size - startIndex)
                    appLogger.debug("RawPreviewLoader", "Found JPEG #$jpegCount start marker at offset ${totalBytesRead - window.size + startIndex}")
                }
            } else {
                jpegBuffer.write(buffer, 0, bytesRead)
            }

            if (jpegStartFound) {
                val jpegBytes = jpegBuffer.toByteArray()
                val endIndex = findJpegEndIndex(jpegBytes)
                if (endIndex > 0) {
                    val finalJpeg = jpegBytes.copyOfRange(0, endIndex + 2)
                    val jpegDimensions = parseJpegDimensions(finalJpeg)
                    appLogger.debug(
                        "RawPreviewLoader",
                        "Found complete JPEG #$jpegCount: ${finalJpeg.size / 1024}KB, dimensions=${jpegDimensions?.first}x${jpegDimensions?.second}"
                    )
                    if (jpegDimensions != null &&
                        (jpegDimensions.first < MIN_PREVIEW_DIMENSION || jpegDimensions.second < MIN_PREVIEW_DIMENSION)
                    ) {
                        appLogger.debug(
                            "RawPreviewLoader",
                            "Skipping small thumbnail ${jpegDimensions.first}x${jpegDimensions.second}, searching for larger preview"
                        )
                        jpegStartFound = false
                        jpegBuffer = ByteArrayOutputStream(BUFFER_SIZE)
                        searchOffset = 0
                        val remainingStart = endIndex + 2
                        if (remainingStart < jpegBytes.size) {
                            val remainingWindow = jpegBytes.copyOfRange(remainingStart, jpegBytes.size)
                            val nextStart = findJpegStartIndex(remainingWindow, 0)
                            if (nextStart >= 0) {
                                jpegStartFound = true
                                jpegCount++
                                jpegBuffer.write(remainingWindow, nextStart, remainingWindow.size - nextStart)
                                appLogger.debug("RawPreviewLoader", "Found JPEG #$jpegCount start marker in remaining window")
                            }
                        }
                        if (bytesRead == buffer.size) {
                            carryOver = window.copyOfRange(window.size - OVERLAP, window.size)
                        } else {
                            carryOver = ByteArray(0)
                        }
                        continue
                    }
                    appLogger.info(
                        "RawPreviewLoader",
                        "Extracting preview JPEG #$jpegCount: ${finalJpeg.size / 1024}KB, ${jpegDimensions?.first}x${jpegDimensions?.second}"
                    )
                    return decodeJpegWithSampleSize(finalJpeg)
                }
            }

            if (bytesRead == buffer.size) {
                carryOver = window.copyOfRange(window.size - OVERLAP, window.size)
            } else {
                carryOver = ByteArray(0)
            }
        }

        if (jpegStartFound) {
            val jpegBytes = jpegBuffer.toByteArray()
            val endIndex = findJpegEndIndex(jpegBytes)
            if (endIndex > 0) {
                val finalJpeg = jpegBytes.copyOfRange(0, endIndex + 2)
                val jpegDimensions = parseJpegDimensions(finalJpeg)
                if (jpegDimensions != null &&
                    (jpegDimensions.first < MIN_PREVIEW_DIMENSION || jpegDimensions.second < MIN_PREVIEW_DIMENSION)
                ) {
                    appLogger.debug("RawPreviewLoader", "Last JPEG too small: ${jpegDimensions.first}x${jpegDimensions.second}")
                    return null
                }
                appLogger.info(
                    "RawPreviewLoader",
                    "Extracting final JPEG #$jpegCount: ${finalJpeg.size / 1024}KB, ${jpegDimensions?.first}x${jpegDimensions?.second}"
                )
                return decodeJpegWithSampleSize(finalJpeg)
            }
        }

        appLogger.warning("RawPreviewLoader", "No suitable preview JPEG found after reading ${totalBytesRead / 1024}KB (found $jpegCount JPEGs)")
        return null
    }

    private fun findJpegStartIndex(bytes: ByteArray, startOffset: Int = 0): Int {
        if (bytes.size < 3) return -1
        val limit = bytes.size - 1
        var i = startOffset.coerceIn(0, limit)
        while (i < limit) {
            val b0 = (bytes[i].toInt() and 0xFF)
            if (b0 == 0xFF && i + 1 < limit) {
                val b1 = (bytes[i + 1].toInt() and 0xFF)
                if (b1 == 0xD8) {
                    return i
                }
                if (b1 != 0x00 && b1 != 0xFF && i + 3 < limit) {
                    val segLen = ((bytes[i + 2].toInt() and 0xFF) shl 8) or (bytes[i + 3].toInt() and 0xFF)
                    if (segLen >= 2) {
                        i += 2 + segLen
                        continue
                    }
                }
            }
            i++
        }
        return -1
    }

    private fun findJpegEndIndex(bytes: ByteArray): Int {
        var i = 2
        while (i < bytes.size - 1) {
            if ((bytes[i].toInt() and 0xFF) == 0xFF) {
                val marker = bytes[i + 1].toInt() and 0xFF
                if (marker == 0xD9) return i + 1
                if (marker != 0x00 && marker != 0xFF) {
                    if (marker in 0xD0..0xD7) {
                        i += 2
                        continue
                    }
                    if (i + 3 < bytes.size) {
                        val segLen = ((bytes[i + 2].toInt() and 0xFF) shl 8) or (bytes[i + 3].toInt() and 0xFF)
                        if (segLen >= 2) {
                            i += 2 + segLen
                            continue
                        }
                    }
                }
                i += 2
            } else {
                i++
            }
        }
        for (j in (bytes.size - 2).coerceAtLeast(2) until bytes.size) {
            if ((bytes[j].toInt() and 0xFF) == 0xFF && j + 1 < bytes.size && (bytes[j + 1].toInt() and 0xFF) == 0xD9) {
                return j + 1
            }
        }
        return -1
    }

    private fun parseJpegDimensions(jpegBytes: ByteArray): Pair<Int, Int>? {
        var i = 2
        while (i < jpegBytes.size - 8) {
            if ((jpegBytes[i].toInt() and 0xFF) != 0xFF) {
                i++
                continue
            }
            val marker = jpegBytes[i + 1].toInt() and 0xFF
            if (marker == 0xC0 || marker == 0xC1 || marker == 0xC2) {
                if (i + 8 < jpegBytes.size) {
                    val height = ((jpegBytes[i + 5].toInt() and 0xFF) shl 8) or (jpegBytes[i + 6].toInt() and 0xFF)
                    val width = ((jpegBytes[i + 7].toInt() and 0xFF) shl 8) or (jpegBytes[i + 8].toInt() and 0xFF)
                    if (height > 0 && width > 0) return Pair(width, height)
                }
            }
            if (marker == 0xD9 || marker == 0xDA) break
            if (marker in 0xD0..0xD7) {
                i += 2
                continue
            }
            if (marker == 0x00 || marker == 0xFF) {
                i += 2
                continue
            }
            if (i + 3 < jpegBytes.size) {
                val segLen = ((jpegBytes[i + 2].toInt() and 0xFF) shl 8) or (jpegBytes[i + 3].toInt() and 0xFF)
                if (segLen >= 2) {
                    i += 2 + segLen
                } else {
                    i += 2
                }
            } else {
                i += 2
            }
        }
        return null
    }

    private fun decodeJpegWithSampleSize(jpegBytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, bounds)

        val sampleSize = calculateSampleSize(bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = if (sampleSize >= 4) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, options)
    }

    private fun calculateSampleSize(bounds: BitmapFactory.Options): Int {
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return 1
        val maxDimension = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxDimension / sampleSize > MAX_PREVIEW_SIZE) {
            sampleSize *= 2
        }
        return sampleSize.coerceAtLeast(1)
    }
}
