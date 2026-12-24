package com.dz.market.feature.products

import com.dz.market.domain.util.Bidi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.dz.market.R
import com.dz.market.core.database.entity.ProductEntity
import com.dz.market.core.designsystem.DropdownField
import com.dz.market.domain.model.*
import com.dz.market.domain.util.MoneyFormat
import com.dz.market.domain.util.ProfitEstimate
import java.util.Locale

@Composable
fun ProductListScreen(
    kind: ProductKind,
    onOpen: (ProductKind, String?) -> Unit,
    vm: ProductListViewModel = hiltViewModel(key = kind.name)
) {
    LaunchedEffect(kind) { vm.setKind(kind) }
    val state by vm.state.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val category by vm.category.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val options = remember(kind) { listOf<CategoryOption?>(null) + Categories.options(kind) }
    val selected = options.firstOrNull { it?.key == category }
    val allLabel = stringResource(R.string.products_filter_all)

    Scaffold(floatingActionButton = {
        FloatingActionButton(onClick = { onOpen(kind, null) }) {
            Icon(Icons.Default.Add, stringResource(R.string.add_product))
        }
    }) { pad ->
        Column(Modifier.padding(pad)) {
            OutlinedTextField(
                value = query, onValueChange = vm::setQuery, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text(stringResource(R.string.products_search)) },
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DropdownField(
                    label = stringResource(R.string.products_filter_label),
                    valueText = selected?.let { stringResource(it.labelRes) } ?: allLabel,
                    options = options,
                    optionLabel = { o -> if (o == null) allLabel else stringResource(o.labelRes) },
                    onSelect = { vm.setCategory(it?.key) },
                    modifier = Modifier.weight(1f)
                )
                DropdownField(
                    label = stringResource(R.string.products_sort_label),
                    valueText = stringResource(sort.labelRes),
                    options = ProductSort.entries,
                    optionLabel = { stringResource(it.labelRes) },
                    onSelect = vm::setSort,
                    modifier = Modifier.weight(1f)
                )
            }
            when {
                state.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                state.items.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
                    Text(
                        stringResource(if (state.total == 0) R.string.products_empty else R.string.products_empty_filtered),
                        textAlign = TextAlign.Center
                    )
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.items, key = { it.id }) { p -> ProductCard(p) { onOpen(kind, p.id) } }
                }
            }
        }
    }
}

@Composable
private fun ProductCard(p: ProductEntity, onClick: () -> Unit) {
    val margin = ProfitEstimate.marginPercent(p.sellingPriceMinor, p.supplierPriceMinor, p.shippingMinor)
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (!p.imageUrl.isNullOrBlank())
                    AsyncImage(model = p.imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(Icons.Default.Image, null)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(Bidi.auto(p.name), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(p.brand, p.model).filter { it.isNotBlank() }.joinToString(" • ")
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall)
                Categories.labelRes(p.kind, p.categoryKey)?.let {
                    Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                p.sellingPriceMinor?.let { Text(MoneyFormat.format(it, p.currency), style = MaterialTheme.typography.titleSmall) }
                margin?.let {
                    Text(stringResource(R.string.card_margin, String.format(Locale.US, "%.1f", it)), style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    stringResource(R.string.card_origin, stringResource(p.dataOrigin.labelRes)),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
