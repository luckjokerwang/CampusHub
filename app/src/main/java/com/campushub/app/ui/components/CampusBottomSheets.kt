package com.campushub.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.campushub.app.ui.theme.CampusTheme

@Composable
fun <T> CampusOptionSheet(
    title: String,
    items: List<T>,
    itemTitle: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    itemSubtitle: (T) -> String? = { null },
    itemTrailing: @Composable RowScope.(T) -> Unit = {}
) {
    val palette = CampusTheme.palette
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.ink,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            items.forEach { item ->
                ListRow(
                    title = itemTitle(item),
                    subtitle = itemSubtitle(item),
                    onClick = { onSelect(item) },
                    trailing = { itemTrailing(item) }
                )
            }
        }
    }
}
