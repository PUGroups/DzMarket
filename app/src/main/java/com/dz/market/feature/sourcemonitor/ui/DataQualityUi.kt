package com.dz.market.feature.sourcemonitor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.dz.market.R
import com.dz.market.core.designsystem.*
import com.dz.market.core.designsystem.DropdownField
import com.dz.market.domain.model.PhysicalCategory
import com.dz.market.domain.quality.SourceVerdict
import com.dz.market.feature.sourcemonitor.data.SourceCategoryRuleEntity
import com.dz.market.feature.sourcemonitor.data.SourceObservationEntity
import kotlinx.serialization.json.Json

/** ملخّص صدق البيانات لمصدر: حكم آخر فحص، الأعداد، ومسار تطابق السلع عبر الزمن. [list] من الأحدث. */
@Composable
internal fun ObservationSummary(list: List<SourceObservationEntity>) {
    val last = list.first()
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(last.verdict.labelRes), style = MaterialTheme.typography.bodyMedium,
            color = when (last.verdict) {
                SourceVerdict.CONFIRMED -> okColor
                SourceVerdict.UNPROVEN, SourceVerdict.NO_DATA -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.error
            }
        )
        if (last.total > 0) Text(stringResource(R.string.obs_counts, last.total, last.trusted, last.confirmed, last.sampled), style = MaterialTheme.typography.bodySmall)
        val trend = list.mapNotNull { it.matchPercent }.take(6).reversed()
        if (trend.isNotEmpty()) Text(
            stringResource(R.string.obs_match, trend.joinToString(" > ") { "$it%" }),
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content)
        )
        val types = remember(last.distribution) {
            runCatching { Json.decodeFromString<Map<String, Int>>(last.distribution) }.getOrDefault(emptyMap()).entries.sortedByDescending { it.value }.take(3)
        }
        if (types.isNotEmpty()) {
            val names = types.map { (k, n) ->
                stringResource(PhysicalCategory.entries.firstOrNull { it.key == k }?.labelRes ?: R.string.label_unknown) + " ($n)"
            }
            Text(stringResource(R.string.obs_types, names.joinToString(" · ")), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun GoodsRuleDialog(initial: SourceCategoryRuleEntity, onDismiss: () -> Unit, onSave: (SourceCategoryRuleEntity) -> Unit) {
    var category by remember { mutableStateOf(PhysicalCategory.entries.firstOrNull { it.key == initial.categoryKey }) }
    var include by remember { mutableStateOf(initial.includeWords) }
    var exclude by remember { mutableStateOf(initial.excludeWords) }
    val none = stringResource(R.string.goods_none)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.goods_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DropdownField(
                    stringResource(R.string.field_category), category?.let { stringResource(it.labelRes) } ?: none,
                    listOf<PhysicalCategory?>(null) + PhysicalCategory.entries, { c -> c?.let { stringResource(it.labelRes) } ?: none },
                    { category = it }, Modifier.fillMaxWidth()
                )
                OutlinedTextField(include, { include = it }, label = { Text(stringResource(R.string.goods_include)) })
                OutlinedTextField(exclude, { exclude = it }, label = { Text(stringResource(R.string.goods_exclude)) })
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(SourceCategoryRuleEntity(initial.sourceId, category?.key, include.trim(), exclude.trim())) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
