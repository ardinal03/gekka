package com.aex.noctis.data.media

import android.graphics.Bitmap
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.preset.CubeLutData

/**
 * Decoupled callback injected by the Composition Root (`:app/di`) so `:data` never depends on `:engine`.
 */
fun interface BitmapGrader {
    fun grade(source: Bitmap, grade: ResolvedShaderGrade, lutData: CubeLutData?): Bitmap
}
