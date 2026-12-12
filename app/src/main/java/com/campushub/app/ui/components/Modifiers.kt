package com.campushub.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier

/** 无涟漪点击（用于卡片内部的小文字链，避免与整卡点击的涟漪叠加）。 */
fun Modifier.clickableNoIndication(onClick: () -> Unit): Modifier =
    clickable(interactionSource = null, indication = null, onClick = onClick)
