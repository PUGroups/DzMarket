package com.dz.market.feature.competition

import com.dz.market.domain.util.Bidi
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
import com.dz.market.core.database.*
import com.dz.market.core.database.entity.*
import com.dz.market.core.designsystem.*
import com.dz.market.data.repository.ExchangeRateRepository
import com.dz.market.domain.calculator.RateTable
import com.dz.market.domain.market.*
import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.CompetitionLevel
import com.dz.market.domain.model.RateType
import com.dz.market.domain.util.MoneyFormat
import com.dz.market.domain.util.MoneyParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CompetitionState(val product: ProductEntity? = null, val result: CompetitionResult? = null, val items: List<CompetitorItem> = emptyList(), val manual: List<ListingEntity> = emptyList())

internal fun competitors(p: ProductEntity, query: String, found: List<DiscoveredListingEntity>, manual: List<ListingEntity>, rates: List<RateTable>, sites: Map<String, String>): List<CompetitorItem> {
    val to = AppCurrency.fromCode(p.currency)
    fun conv(minor: Long?, c: String): Long? = when {
        minor == null -> null
        c == p.currency -> minor
        else -> { val from = AppCurrency.fromCode(c); if (from == null || to == null) null else rates.firstNotNullOfOrNull { it.convert(minor, from, to) } }
    }
    return found.filter { TitleMatch.matches(query, it.title) }.map { CompetitorItem(it.title, conv(it.priceMinor.takeIf { _ -> it.quality.trusted }, it.currency), it.seller, sites[it.marketplaceId], it.availability, it.firstSeenAt) } +
        manual.map { CompetitorItem(it.title, conv(it.priceMinor, it.currency), it.seller, null, seenAt = it.observedAt) }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CompetitionViewModel @Inject constructor(
    private val productDao: ProductDao, discovery: DiscoveryDao, private val listings: ListingDao, markets: MarketplaceDao, rates: ExchangeRateRepository
) : ViewModel() {
    val products = loadingStateOf(productDao.observeAllActive())
    private val selected = MutableStateFlow<String?>(null)
    val query = MutableStateFlow("")
    private val base = combine(discovery.observeAll(), markets.observeAll(), rates.tables) { d, m, t -> Triple(d, m.associate { it.id to it.name }, RateType.entries.mapNotNull { t[it] }) }
    val state = stateOf(combine(selected, productDao.observeAllActive(), query, base, selected.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else listings.observeForProduct(id) }) { id, all, q, (d, sites, r), manual ->
        val p = all.firstOrNull { it.id == id } ?: return@combine CompetitionState()
        val items = competitors(p, q, d, manual, r, sites)
        CompetitionState(p, CompetitionAnalyzer.analyze(items, p.sellingPriceMinor, System.currentTimeMillis()), items.sortedWith(compareBy(nullsLast<Long>()) { c: CompetitorItem -> c.priceMinor }), manual)
    }, CompetitionState())

    fun select(p: ProductEntity) { selected.value = p.id; query.value = listOfNotNull(p.brand?.takeIf { it !in p.name }, p.name).joinToString(" ") }
    fun apply(level: CompetitionLevel) = viewModelScope.launch { selected.value?.let { productDao.getById(it) }?.let { productDao.upsert(it.copy(competition = level)) } }
    fun add(title: String, price: Long?, seller: String, url: String) = viewModelScope.launch {
        val p = state.value.product ?: return@launch
        listings.insert(ListingEntity(productId = p.id, title = title.trim(), priceMinor = price, currency = p.currency, seller = seller.trim().ifEmpty { null }, url = url.trim().ifEmpty { null }))
    }
    fun remove(id: Long) = viewModelScope.launch { listings.delete(id) }
}

@Composable
fun CompetitionScreen(vm: CompetitionViewModel = hiltViewModel()) {
    val products = vm.products.collectAsStateWithLifecycle().value ?: return; val s by vm.state.collectAsStateWithLifecycle(); val query by vm.query.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    if (products.isEmpty()) { EmptyState(R.string.ph_no_products); return }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { ProductPicker(products, s.product, onSelect = vm::select) }
        val p = s.product; val r = s.result
        if (p == null || r == null) item { Text(stringResource(R.string.comp_pick)) }
        else {
            item { TextInput(query, { vm.query.value = it }, R.string.comp_query) }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        fun m(v: Long?) = v?.let { MoneyFormat.format(it, p.currency) } ?: "—"
                        InfoRow(stringResource(R.string.field_competition), r.level?.let { stringResource(it.labelRes) } ?: stringResource(R.string.comp_no_data))
                        InfoRow(stringResource(R.string.comp_listings), r.listings.toString()); InfoRow(stringResource(R.string.comp_sellers), r.sellers.toString())
                        InfoRow(stringResource(R.string.ph_stat_min), m(r.minMinor)); InfoRow(stringResource(R.string.comp_median), m(r.medianMinor))
                        InfoRow(stringResource(R.string.ph_stat_avg), m(r.avgMinor)); InfoRow(stringResource(R.string.ph_stat_max), m(r.maxMinor))
                        InfoRow(stringResource(R.string.comp_new30), r.newLast30Days.toString()); InfoRow(stringResource(R.string.comp_instock), "${r.inStock}/${r.listings}")
                        r.cheaperPercent?.let { InfoRow(stringResource(R.string.comp_cheaper), "$it%") }
                        val top = r.buckets.maxOfOrNull { it.count } ?: 0
                        r.buckets.forEach { b ->
                            Text("${m(b.fromMinor)} – ${m(b.toMinor)}: ${b.count}", style = MaterialTheme.typography.bodySmall)
                            LinearProgressIndicator({ if (top == 0) 0f else b.count / top.toFloat() }, Modifier.fillMaxWidth())
                        }
                        Text(stringResource(R.string.comp_note), style = MaterialTheme.typography.bodySmall)
                        r.level?.let { l -> if (l != p.competition) TextButton({ vm.apply(l) }) { Text(stringResource(R.string.comp_apply)) } }
                    }
                }
            }
            item { OutlinedButton({ adding = true }) { Text(stringResource(R.string.comp_add)) } }
            items(s.manual, key = { "m${it.id}" }) { l ->
                Row(Modifier.fillMaxWidth()) {
                    Text("${Bidi.auto(l.title)} · ${l.priceMinor?.let { MoneyFormat.format(it, l.currency) } ?: "—"}", Modifier.weight(1f))
                    TextButton({ vm.remove(l.id) }) { Text(stringResource(R.string.calc_delete)) }
                }
            }
            items(s.items.filter { it.site != null }.take(50)) { i ->
                Column { Text(Bidi.auto(i.title), maxLines = 2); InfoRow(listOfNotNull(i.site, i.seller).joinToString(" · "), i.priceMinor?.let { MoneyFormat.format(it, p.currency) } ?: "—"); HorizontalDivider() }
            }
        }
    }
    if (adding) {
        var t by remember { mutableStateOf("") }; var pr by remember { mutableStateOf("") }; var se by remember { mutableStateOf("") }; var u by remember { mutableStateOf("") }
        val price = MoneyParser.toMinor(pr)
        FormDialog(R.string.comp_add, t.isNotBlank() && (pr.isBlank() || price != null), { adding = false }, { vm.add(t, price, se, u); adding = false }) {
            TextInput(t, { t = it }, R.string.field_name); TextInput(pr, { pr = it }, R.string.ph_price_field, keyboard = KeyboardType.Decimal)
            TextInput(se, { se = it }, R.string.ph_seller_field); TextInput(u, { u = it }, R.string.field_source_url, keyboard = KeyboardType.Uri)
        }
    }
}
