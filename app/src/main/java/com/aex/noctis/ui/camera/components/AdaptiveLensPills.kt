package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

@Composable
fun AdaptiveLensPills(
    lenses: List<LensType>,
    activeLens: LensType,
    onSelectLens: (LensType) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(NoctisDimens.PillCorner),
        color = NoctisColors.SurfacePill
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            lenses.forEach { lens ->
                val isSelected = lens == activeLens
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) NoctisColors.BackgroundPure else Color.Transparent)
                        .border(
                            width = if (isSelected) 1.dp else 0.dp,
                            color = if (isSelected) NoctisColors.AccentAmber else Color.Transparent,
                            shape = CircleShape
                        )
                        .clickable { onSelectLens(lens) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = lens.pillLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) NoctisColors.AccentAmber else NoctisColors.TextPrimary
                    )
                }
            }
        }
    }
}
