package com.dz.market.feature.watchlists

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dz.market.R
import com.dz.market.core.database.PriceHistoryDao
import com.dz.market.core.database.ProductDao
import com.dz.market.core.database.WatchlistDao
import com.dz.market.core.database.entity.*
import com.dz.market.core.designsystem.*
import com.dz.market.domain.util.MoneyFormat
import com.dz.market.domain.util.MoneyParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WatchedProduct(val item: WatchlistItemEntity, val product: ProductEntity, val lastPrice: Long?)
data class WatchlistUi(val list: WatchlistEntity, val items: List<WatchedProduct>)

@HiltViewModel
class WatchlistsViewModel @Inject constructor(private val dao: WatchlistDao, products: ProductDao, history: PriceHistoryDao) : ViewModel() {
    val products = stateOf(products.observeAllActive(), emptyList())
    val lists = loadingStateOf(combine(dao.observeAll(), dao.observeItems(), products.observeAllActive(), history.observeSince(0)) { l, items, all, rows ->
        val byId = all.associateBy { it.id }
        val last = rows.groupBy { it.productId }
        l.map { w -> WatchlistUi(w, items.filter { it.watchlistId == w.id }.mapNotNull { i -> byId[i.productId]?.let { p -> WatchedProduct(i, p, last[p.id]?.lastOrNull { it.currency == p.currency }?.priceMinor ?: p.sellingPriceMinor) } }) }
    })
    fun create(name: String) = viewModelScope.launch { dao.insert(WatchlistEntity(name = name.trim())) }
    fun delete(id: Long) = viewModelScope.launch { dao.delete(id) }
    fun put(i: WatchlistItemEntity) = viewModelScope.launch { dao.upsertItem(i) }
    fun remove(i: WatchlistItemEntity) = viewModelScope.launch { dao.removeItem(i.watchlistId, i.productId) }
}

@Composable
fun WatchlistsScreen(vm: WatchlistsViewModel = hiltViewModel()) {
    val lists = vm.lists.collectAsStateWithLifecycle().value ?: return; val products by vm.products.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }; var deleting by remember { mutableStateOf<WatchlistEntity?>(null) }
    var addTo by remember { mutableStateOf<WatchlistUi?>(null) }; var editing by remember { mutableStateOf<WatchedProduct?>(null) }
    Scaffold(floatingActionButton = { ExtendedFloatingActionButton({ creating = true }) { Text(stringResource(R.string.wl_new)) } }) { pad ->
        if (lists.isEmpty()) EmptyState(R.string.wl_empty, Modifier.padding(pad))
        else LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text(stringResource(R.string.wl_note), style = MaterialTheme.typography.bodySmall) }
            items(lists, key = { it.list.id }) { w ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(w.list.name, style = MaterialTheme.typography.titleMedium)
                        w.items.forEach { i ->
                            InfoRow(i.product.name, i.lastPrice?.let { MoneyFormat.format(it, i.product.currency) } ?: "—")
                            Row {
                                TextButton({ editing = i }) { Text(i.item.targetMinor?.let { stringResource(R.string.wl_target, MoneyFormat.format(it, i.product.currency)) } ?: stringResource(R.string.wl_set_target)) }
                                TextButton({ vm.remove(i.item) }) { Text(stringResource(R.string.wl_remove)) }
                            }
                        }
                        Row {
                            TextButton({ addTo = w }, enabled = products.any { p -> w.items.none { it.product.id == p.id } }) { Text(stringResource(R.string.wl_add)) }
                            TextButton({ deleting = w.list }) { Text(stringResource(R.string.calc_delete), color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
    if (creating) { var n by remember { mutableStateOf("") }; FormDialog(R.string.wl_new, n.isNotBlank(), { creating = false }, { vm.create(n); creating = false }) { TextInput(n, { n = it }, R.string.field_name) } }
    deleting?.let { d -> ConfirmDialog(stringResource(R.string.wl_delete, d.name), R.string.calc_delete, { deleting = null }) { vm.delete(d.id); deleting = null } }
    addTo?.let { w ->
        val free = products.filter { p -> w.items.none { it.product.id == p.id } }; var p by remember { mutableStateOf(free.firstOrNull()) }
        FormDialog(R.string.wl_add, p != null, { addTo = null }, { vm.put(WatchlistItemEntity(w.list.id, p!!.id)); addTo = null }) { ProductPicker(free, p) { p = it } }
    }
    editing?.let { i ->
        var t by remember { mutableStateOf(i.item.targetMinor?.let(MoneyFormat::toInput).orEmpty()) }; val v = MoneyParser.toMinor(t)?.takeIf { it > 0 }
        FormDialog(R.string.wl_set_target, t.isBlank() || v != null, { editing = null }, { vm.put(i.item.copy(targetMinor = v)); editing = null }) {
            Text(i.product.name); TextInput(t, { t = it }, R.string.ph_price_field, keyboard = KeyboardType.Decimal); Text(i.product.currency)
        }
    }
}
