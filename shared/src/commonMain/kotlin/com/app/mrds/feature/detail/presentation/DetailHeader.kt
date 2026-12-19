package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.ui.theme.ThemeExtras

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailHeader(
    detail: PostDetail,
    onCategory: (slug: String, name: String) -> Unit,
    onTag: (slug: String, label: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = detail.title,
            style = MaterialTheme.typography.headlineSmall,
        )
        val meta = listOfNotNull(
            detail.author?.takeIf { it.isNotBlank() },
            detail.publishedLabel?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (detail.categories.isNotEmpty() || detail.tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                detail.categories.forEach { cat ->
                    AssistChip(
                        onClick = { onCategory(cat.slug, cat.name) },
                        label = { Text(cat.name) },
                    )
                }
                detail.tags.forEach { tag ->
                    AssistChip(
                        onClick = { onTag(tag.url, tag.text) },
                        label = { Text("#${tag.text}") },
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = ThemeExtras.semantic.hairlineDivider,
        )
    }
}
