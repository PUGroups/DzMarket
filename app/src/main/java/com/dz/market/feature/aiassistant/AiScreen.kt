package com.dz.market.feature.aiassistant

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dz.market.R
import com.dz.market.core.database.*
import com.dz.market.core.database.entity.*
import com.dz.market.core.datastore.*
import com.dz.market.core.designsystem.*
import com.dz.market.data.repository.ExchangeRateRepository
import com.dz.market.domain.ai.*
import com.dz.market.domain.market.CompetitionAnalyzer
import com.dz.market.domain.model.RateType
import com.dz.market.domain.util.*
import com.dz.market.feature.competition.competitors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** البيانات التي تُرسَل للنموذج، كل رقم مع مصدره. المستخدم يستطيع قراءتها كاملة قبل الإرسال. */
class MarketContext @Inject constructor(
    private val products: ProductDao, private val history: PriceHistoryDao, private val licenses: LicenseDao, private val discovery: DiscoveryDao,
    private val listings: ListingDao, private val markets: MarketplaceDao, private val rates: ExchangeRateRepository
) {
    suspend fun build(ids: List<String>): String {
        if (ids.isEmpty()) return "No product selected."
        val now = System.currentTimeMillis(); val found = discovery.observeAll().first(); val sites = markets.all().associate { it.id to it.name }
        val t = rates.tables.first().let { m -> RateType.entries.mapNotNull { m[it] } }
        return ids.mapNotNull { products.getById(it) }.map { p ->
            fun m(v: Long?) = v?.let { MoneyFormat.format(it, p.currency) } ?: "missing"
            val st = PriceStatsCalculator.compute(history.observeBetween(p.id, p.currency, now - 90L * 24 * 3600 * 1000, now).first().map { PricePoint(it.recordedAt, it.priceMinor) })
            val c = CompetitionAnalyzer.analyze(competitors(p, p.name, found, listings.observeForProduct(p.id).first(), t, sites), p.sellingPriceMinor, now)
            val lic = licenses.get(p.id)
            buildString {
                appendLine("Product: ${p.name.take(200)} [${p.kind}, ${p.categoryKey}]")
                appendLine("Origin of the product figures: ${p.dataOrigin}")
                appendLine("Selling price: ${m(p.sellingPriceMinor)}; supplier price: ${m(p.supplierPriceMinor)}; shipping: ${m(p.shippingMinor)}")
                appendLine("Simple margin (no ads, returns or fees; estimate): " + (ProfitEstimate.marginPercent(p.sellingPriceMinor, p.supplierPriceMinor, p.shippingMinor)?.let { String.format(Locale.US, "%.1f%%", it) } ?: "missing"))
                appendLine("Availability: ${p.availability}; competition level set by user: ${p.competition ?: "missing"}")
                appendLine(if (st == null) "Price history 90 days: missing" else "Price history 90 days: ${st.count} records, min ${m(st.min.priceMinor)}, max ${m(st.max.priceMinor)}, average ${m(st.avgMinor)}, change ${st.changePercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "missing"}")
                appendLine(if (c.listings == 0) "Competing listings seen by the app: none (this is missing data, not low competition)" else "Competing listings seen by the app (imported, not sales): ${c.listings}, sellers ${c.sellers}, min ${m(c.minMinor)}, median ${m(c.medianMinor)}, max ${m(c.maxMinor)}")
                if (lic != null) append("License: ${lic.type}, commercial use ${lic.commercialUse}, resale ${lic.resale}")
            }.trim()
        }.joinToString("\n\n")
    }
}

data class AiUi(val turns: List<AiTurn> = emptyList(), val busy: Boolean = false, val error: String? = null)

@HiltViewModel
class AiViewModel @Inject constructor(
    productDao: ProductDao, private val context: MarketContext, private val settings: SettingsStore, private val secrets: SecretStore, client: OkHttpClient, @ApplicationContext private val ctx: Context
) : ViewModel() {
    private val http = client.newBuilder().readTimeout(120, TimeUnit.SECONDS).followRedirects(false).build()
    val products = stateOf(productDao.observeAllActive(), emptyList()); val hasKey = stateOf(secrets.present.map { SecretName.AI_KEY in it }, null)
    val selected = MutableStateFlow<List<String>>(emptyList()); val ui = MutableStateFlow(AiUi()); val preview = MutableStateFlow<String?>(null)

    fun toggle(id: String) { selected.update { if (id in it) it - id else if (it.size < 5) it + id else it }; preview.value = null }
    fun showData() = viewModelScope.launch { preview.value = if (preview.value == null) context.build(selected.value) else null }
    fun clear() { ui.value = AiUi() }

    fun ask(question: String) = viewModelScope.launch {
        if (ui.value.busy) return@launch
        val turns = ui.value.turns + AiTurn(true, question.trim()); ui.value = AiUi(turns, busy = true)
        ui.value = try {
            val key = secrets.get(SecretName.AI_KEY)
            if (key == null) AiUi(turns.dropLast(1), error = ctx.getString(R.string.ai_no_key))
            else {
                val s = settings.current(); val r = AiProtocol.request(s.aiProvider, s.aiUrl, key, s.aiModel, context.build(selected.value), turns.takeLast(11))
                val (code, body) = withContext(Dispatchers.IO) {
                    val req = Request.Builder().url(r.url).apply { r.headers.forEach { (k, v) -> header(k, v) } }.post(r.body.toRequestBody("application/json".toMediaType())).build()
                    http.newCall(req).execute().use { it.code to it.body?.string().orEmpty() }
                }
                val a = if (code == 200) AiProtocol.answer(s.aiProvider, body) else null
                if (a != null) AiUi(turns + AiTurn(false, a)) else AiUi(turns.dropLast(1), error = ctx.getString(R.string.ai_error, code, AiProtocol.error(body).orEmpty()))
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { AiUi(turns.dropLast(1), error = ctx.getString(R.string.ai_network)) }
    }
}

@Composable
fun AiScreen(vm: AiViewModel = hiltViewModel()) {
    val products by vm.products.collectAsStateWithLifecycle(); val hasKey by vm.hasKey.collectAsStateWithLifecycle(); val selected by vm.selected.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle(); val preview by vm.preview.collectAsStateWithLifecycle(); var q by remember { mutableStateOf("") }
    val quick = listOf(R.string.ai_q1, R.string.ai_q2, R.string.ai_q3, R.string.ai_q4)
    if (hasKey == false) { EmptyState(R.string.ai_no_key); return }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(stringResource(R.string.ai_pick, selected.size))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { products.forEach { p -> FilterChip(p.id in selected, { vm.toggle(p.id) }, { Text(p.name, maxLines = 1) }) } }
                TextButton({ vm.showData() }) { Text(stringResource(R.string.ai_data)) }
                preview?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Text(stringResource(R.string.ai_note), style = MaterialTheme.typography.bodySmall)
            }
            if (ui.turns.isEmpty()) items(quick) { id -> val t = stringResource(id); SuggestionChip({ vm.ask(t) }, { Text(t) }, enabled = selected.isNotEmpty() && !ui.busy) }
            items(ui.turns) { t ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = if (t.fromUser) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                    SelectionContainer { Text(t.text, Modifier.padding(12.dp)) }
                }
            }
            if (ui.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            ui.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            if (ui.turns.isNotEmpty() && !ui.busy) item { TextButton({ vm.clear() }) { Text(stringResource(R.string.calc_reset)) } }
        }
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), placeholder = { Text(stringResource(R.string.ai_ask)) }, maxLines = 4)
            Button({ vm.ask(q); q = "" }, enabled = q.isNotBlank() && !ui.busy) { Text(stringResource(R.string.ai_send)) }
        }
    }
}
