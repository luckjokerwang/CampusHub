package com.campushub.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.campushub.app.ui.theme.CampusSurfaces.cardDepth
import com.campushub.app.ui.theme.CampusTheme
import com.campushub.app.ui.theme.CampusTokens

@Composable
fun CampusCard(
    modifier: Modifier = Modifier,
    shape: Shape = CampusTokens.Shapes.medium,
    containerColor: Color = CampusTheme.palette.surface,
    bordered: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = CampusTheme.palette
    val base = modifier
        .fillMaxWidth()
        .cardDepth(shape)
        .background(containerColor, shape)
        .let { m ->
            if (bordered) {
                m.border(
                    width = 1.dp,
                    color = palette.line.copy(alpha = CampusTokens.Depth.borderAlpha),
                    shape = shape
                )
            } else {
                m
            }
        }
        .clip(shape)
        .let { m -> if (onClick != null) m.clickable(onClick = onClick) else m }
        .padding(contentPadding)

    Column(modifier = base, content = content)
}

enum class CalloutTone { NEUTRAL, DANGER, INFO }

@Composable
fun CampusCallout(
    text: String,
    modifier: Modifier = Modifier,
    tone: CalloutTone = CalloutTone.NEUTRAL
) {
    val palette = CampusTheme.palette
    val bgColor = when (tone) {
        CalloutTone.NEUTRAL -> palette.fill
        CalloutTone.DANGER -> palette.dangerSoft
        CalloutTone.INFO -> palette.waterSoft
    }
    val textColor = when (tone) {
        CalloutTone.NEUTRAL -> palette.ink2
        CalloutTone.DANGER -> palette.danger
        CalloutTone.INFO -> palette.water
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = textColor,
        modifier = modifier
            .fillMaxWidth()
            .clip(CampusTokens.Shapes.small)
            .background(bgColor)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}
