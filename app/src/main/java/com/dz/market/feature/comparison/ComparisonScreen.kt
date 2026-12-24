package com.dz.market.feature.comparison

import com.dz.market.domain.util.Bidi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.dz.market.R
import com.dz.market.core.database.LicenseDao
import com.dz.market.core.database.PriceHistoryDao
import com.dz.market.core.database.ProductDao
import com.dz.market.core.database.entity.LicenseEntity
import com.dz.market.core.database.entity.ProductEntity
import com.dz.market.core.designsystem.*
import com.dz.market.domain.util.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import java.util.Locale
import javax.inject.Inject

data class Compared(val product: ProductEntity, val license: LicenseEntity?, val stats: PriceStats?)

@HiltViewModel
class ComparisonViewModel @Inject constructor(products: ProductDao, licenses: LicenseDao, history: PriceHistoryDao) : ViewModel() {
    val selected = MutableStateFlow<List<String>>(emptyList())
    val products = loadingStateOf(products.observeAllActive())
    val compared = stateOf(combine(selected, products.observeAllActive(), licenses.observeAll(), history.observeSince(System.currentTimeMillis() - 90L * 24 * 3600 * 1000)) { ids, all, lic, rows ->
        ids.mapNotNull { id -> all.firstOrNull { it.id == id } }.map { p ->
            Compared(p, lic.firstOrNull { it.productId == p.id }, PriceStatsCalculator.compute(rows.filter { it.productId == p.id && it.currency == p.currency }.map { PricePoint(it.recordedAt, it.priceMinor) }))
        }
    }, emptyList())
    fun toggle(id: String) = selected.update { if (id in it) it - id else if (it.size < MAX) it + id else it }
    companion object { const val MAX = 10 }
}

private class CompareRow(val label: Int, val value: @Composable (Compared) -> String)

@Composable
fun ComparisonScreen(vm: ComparisonViewModel = hiltViewModel()) {
    val products = vm.products.collectAsStateWithLifecycle().value ?: return
    val selected by vm.selected.collectAsStateWithLifecycle()
    val items by vm.compared.collectAsStateWithLifecycle()
    if (products.isEmpty()) { EmptyState(R.string.ph_no_products); return }
    val unknown = stringResource(R.string.label_unknown); val none = "—"
    val rows = listOf(
        CompareRow(R.string.cmp_price) { c -> c.product.sellingPriceMinor?.let { MoneyFormat.format(it, c.product.currency) } ?: none },
        CompareRow(R.string.cmp_supplier) { c -> c.product.supplierPriceMinor?.let { MoneyFormat.format(it, c.product.currency) } ?: none },
        CompareRow(R.string.cmp_profit) { c -> ProfitEstimate.profitMinor(c.product.sellingPriceMinor, c.product.supplierPriceMinor, c.product.shippingMinor)?.let { MoneyFormat.format(it, c.product.currency) } ?: none },
        CompareRow(R.string.cmp_margin) { c -> ProfitEstimate.marginPercent(c.product.sellingPriceMinor, c.product.supplierPriceMinor, c.product.shippingMinor)?.let { String.format(Locale.US, "%.1f%%", it) } ?: none },
        CompareRow(R.string.cmp_low90) { c -> c.stats?.let { MoneyFormat.format(it.min.priceMinor, c.product.currency) } ?: none },
        CompareRow(R.string.cmp_avg90) { c -> c.stats?.let { MoneyFormat.format(it.avgMinor, c.product.currency) } ?: none },
        CompareRow(R.string.cmp_change90) { c -> c.stats?.changePercent?.let { Bidi.ltr(String.format(Locale.US, "%+.1f%%", it)) } ?: none },
        CompareRow(R.string.field_competition) { c -> c.product.competition?.let { stringResource(it.labelRes) } ?: unknown },
        CompareRow(R.string.field_availability) { c -> stringResource(c.product.availability.labelRes) },
        CompareRow(R.string.field_origin) { c -> stringResource(c.product.dataOrigin.labelRes) },
        CompareRow(R.string.field_license_type) { c -> c.license?.let { stringResource(it.type.labelRes) } ?: none },
        CompareRow(R.string.field_resale) { c -> c.license?.let { stringResource(it.resale.labelRes) } ?: none },
        CompareRow(R.string.cmp_demand) { _ -> stringResource(R.string.cmp_not_measured) }
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.cmp_pick, selected.size, ComparisonViewModel.MAX))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            products.forEach { p -> FilterChip(p.id in selected, { vm.toggle(p.id) }, { Text(p.name, maxLines = 1) }, enabled = p.id in selected || selected.size < ComparisonViewModel.MAX) }
        }
        if (items.size < 2) Text(stringResource(R.string.cmp_need_two), style = MaterialTheme.typography.bodySmall)
        if (items.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) {
            Column(Modifier.width(120.dp)) {
                Box(Modifier.height(112.dp))
                rows.forEachIndexed { i, row -> CellText(stringResource(row.label), i, bold = true) }
            }
            items.forEach { c ->
                Column(Modifier.width(140.dp)) {
                    Column(Modifier.height(112.dp).padding(4.dp)) {
                        if (!c.product.imageUrl.isNullOrBlank()) AsyncImage(c.product.imageUrl, null, Modifier.size(56.dp), contentScale = ContentScale.Crop) else Spacer(Modifier.size(56.dp))
                        Text(c.product.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                    }
                    rows.forEachIndexed { i, row -> CellText(row.value(c), i) }
                }
            }
        }
    }
}

@Composable
private fun CellText(s: String, row: Int, bold: Boolean = false) = Box(
    Modifier.fillMaxWidth().height(48.dp).background(if (row % 2 == 0) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface).padding(4.dp),
    contentAlignment = androidx.compose.ui.Alignment.CenterStart
) { Text(s, maxLines = 2, overflow = TextOverflow.Ellipsis, style = if (bold) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall) }
