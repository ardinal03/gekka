package com.aex.gekka.domain.model

/**
 * Pure domain models & routing policies for external Share Intents and Batch Preset Studio (`v3.6`).
 */
sealed interface ShareIntentRoute {
    data object None : ShareIntentRoute
    data class SingleEditor(val uri: MediaUri) : ShareIntentRoute
    data class ChooseCollageOrBatch(val uris: List<MediaUri>) : ShareIntentRoute
    data class BatchStudio(
        val uris: List<MediaUri>,
        val truncatedCount: Int = 0
    ) : ShareIntentRoute
}

data class BatchExportProgress(
    val completedCount: Int,
    val totalCount: Int,
    val savedCount: Int,
    val failedCount: Int
)

data class BatchExportResult(
    val savedUris: List<MediaUri>,
    val failedCount: Int,
    val cancelled: Boolean
)

object ShareIntentRoutingPolicy {

    /**
     * Deterministically routes incoming shared/edit image URIs:
     * - `0` valid URIs -> [ShareIntentRoute.None]
     * - `1` URI -> [ShareIntentRoute.SingleEditor]
     * - `2..3` URIs -> [ShareIntentRoute.ChooseCollageOrBatch]
     * - `4+` URIs -> [ShareIntentRoute.BatchStudio] (safely clamped to [maxBatchSize])
     */
    fun resolve(
        rawUris: List<MediaUri>,
        maxBatchSize: Int = GekkaConstants.Storage.MAX_BATCH_PHOTOS,
        maxCollageChoiceSize: Int = GekkaConstants.Storage.MAX_COLLAGE_SHARE_PHOTOS
    ): ShareIntentRoute {
        val cleaned = rawUris
            .asSequence()
            .map { MediaUri(it.value.trim()) }
            .filter { it.value.isNotEmpty() }
            .distinct()
            .toList()
        if (cleaned.isEmpty()) return ShareIntentRoute.None
        if (cleaned.size == 1) return ShareIntentRoute.SingleEditor(cleaned.first())
        if (cleaned.size <= maxCollageChoiceSize) {
            return ShareIntentRoute.ChooseCollageOrBatch(cleaned)
        }
        val clamped = cleaned.take(maxBatchSize.coerceAtLeast(1))
        return ShareIntentRoute.BatchStudio(
            uris = clamped,
            truncatedCount = (cleaned.size - clamped.size).coerceAtLeast(0)
        )
    }
}
