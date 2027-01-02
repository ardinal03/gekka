package com.aex.gekka.domain.model

data class ExternalMediaMeta(
    val isVideo: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L
)
