package com.aex.gekka.data.local

import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.preset.CubeLutData

/**
 * Thread-safe bounded LRU cache for parsed `.cube` 3D LUTs that enforces both entry count and
 * total byte budget (`FloatArray` memory), prioritizing eviction of user-imported LUTs over
 * bundled `asset://luts/` presets.
 */
internal class BoundedLutCache(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES
) {
    init {
        require(maxEntries > 0) { "maxEntries must be positive (was $maxEntries)" }
        require(maxTotalBytes > 0L) { "maxTotalBytes must be positive (was $maxTotalBytes)" }
    }

    private val entries = LinkedHashMap<String, CubeLutData>(maxEntries, 0.75f, true)
    private var totalBytes: Long = 0L

    @Synchronized
    fun get(key: String): CubeLutData? = entries[key]

    @Synchronized
    fun put(key: String, value: CubeLutData) {
        val newBytes = entryBytes(value)
        if (newBytes > maxTotalBytes) {
            remove(key)
            return
        }
        entries.remove(key)?.let { previous ->
            totalBytes = (totalBytes - entryBytes(previous)).coerceAtLeast(0L)
        }
        while (entries.size >= maxEntries || totalBytes + newBytes > maxTotalBytes) {
            val evictKey = entries.keys.firstOrNull { !Storage.isBundledLutPath(it) }
                ?: entries.keys.firstOrNull()
                ?: break
            entries.remove(evictKey)?.let { evicted ->
                totalBytes = (totalBytes - entryBytes(evicted)).coerceAtLeast(0L)
            }
        }
        entries[key] = value
        totalBytes += newBytes
    }

    @Synchronized
    fun remove(key: String): CubeLutData? {
        val removed = entries.remove(key) ?: return null
        totalBytes = (totalBytes - entryBytes(removed)).coerceAtLeast(0L)
        return removed
    }

    @Synchronized
    fun size(): Int = entries.size

    @Synchronized
    fun currentBytes(): Long = totalBytes

    private fun entryBytes(data: CubeLutData): Long =
        data.rgbData.size.toLong() * Float.SIZE_BYTES.toLong()

    companion object {
        const val DEFAULT_MAX_ENTRIES: Int = 24
        const val DEFAULT_MAX_TOTAL_BYTES: Long = 20L * 1024L * 1024L
    }
}
