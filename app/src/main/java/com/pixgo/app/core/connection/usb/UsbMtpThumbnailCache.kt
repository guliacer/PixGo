package com.pixgo.app.core.connection.usb

import java.util.LinkedHashMap

internal class BoundedThumbnailCache(private val maxBytes: Long) {
    private val cache = LinkedHashMap<Int, ByteArray>(16, 0.75f, true)
    private var totalBytes: Long = 0L

    @Synchronized
    fun put(handle: Int, bytes: ByteArray) {
        cache.remove(handle)?.let { totalBytes -= it.size.toLong() }
        cache[handle] = bytes
        totalBytes += bytes.size.toLong()
        trimToSize()
    }

    @Synchronized
    operator fun set(handle: Int, bytes: ByteArray) = put(handle, bytes)

    @Synchronized
    operator fun get(handle: Int): ByteArray? = cache[handle]

    @Synchronized
    fun containsKey(handle: Int): Boolean = cache.containsKey(handle)

    @Synchronized
    fun size(): Int = cache.size

    @Synchronized
    fun bytes(): Long = totalBytes

    @Synchronized
    fun compute(handle: Int, remappingFunction: (Int, ByteArray?) -> ByteArray?): ByteArray? {
        val existing = cache[handle]
        val newValue = remappingFunction(handle, existing)
        if (newValue != null) {
            put(handle, newValue)
        } else if (existing != null) {
            cache.remove(handle)
            totalBytes -= existing.size.toLong()
        }
        return newValue
    }

    private fun trimToSize() {
        val iter = cache.entries.iterator()
        while (totalBytes > maxBytes && iter.hasNext()) {
            val entry = iter.next()
            iter.remove()
            totalBytes -= entry.value.size.toLong()
        }
    }
}
