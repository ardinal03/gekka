package com.aex.gekka.data.media

import android.graphics.Bitmap
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.preset.CubeLutData

/**
 * Decoupled callback injected by the Composition Root (`:app/di`) so `:data` never depends on `:engine`.
 */
public fun interface BitmapGrader {
    public fun grade(source: Bitmap, grade: ResolvedShaderGrade, lutData: CubeLutData?): Bitmap
}
