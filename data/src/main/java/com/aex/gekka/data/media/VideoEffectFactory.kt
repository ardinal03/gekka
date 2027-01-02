package com.aex.gekka.data.media

import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.preset.CubeLutData

/**
 * Narrow `:data` port creating a Media3 video [Effect] (backed by `:engine` `GekkaMedia3GlEffect`)
 * so trimmed/exported videos match the live viewfinder shader pipeline.
 */
fun interface VideoEffectFactory {
    @OptIn(UnstableApi::class)
    fun create(grade: ResolvedShaderGrade, lutData: CubeLutData?): Effect
}
