package com.aex.gekka.data.local

import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.preset.CubeLutData

/**
 * Thread-safe bounded LRU cache for parsed `.cube` 3D LUTs that prioritizes evicting user-imported
 * LUTs before bundled `asset://luts/` presets so built-in preset switches remain instant.
 */
internal class BoundedLutCache(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) {
    private val entries = LinkedHashMap<String, CubeLutData>(maxEntries, 0.75f, true)

    @Synchronized
    fun get(key: String): CubeLutData? = entries[key]

    @Synchronized
    fun put(key: String, value: CubeLutData) {
        if (entries.containsKey(key)) {
            entries[key] = value
            return
        }
        while (entries.size >= maxEntries) {
            val evictKey = entries.keys.firstOrNull { !Storage.isBundledLutPath(it) }
                ?: entries.keys.firstOrNull()
                ?: break
            entries.remove(evictKey)
        }
        entries[key] = value
    }

    @Synchronized
    fun remove(key: String): CubeLutData? = entries.remove(key)

    @Synchronized
    fun size(): Int = entries.size

    companion object {
        const val DEFAULT_MAX_ENTRIES: Int = 24
    }
}
