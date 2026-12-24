package com.dz.market.feature.pricehistory

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dz.market.R
import com.dz.market.core.database.PriceHistoryDao
import com.dz.market.core.database.ProductDao
import com.dz.market.core.database.entity.ProductEntity
import com.dz.market.data.repository.PriceHistoryRepository
import com.dz.market.domain.model.DataOrigin
import com.dz.market.domain.util.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

private data class Query(val id: String?, val currency: String, val range: RangeOption, val from: String, val to: String)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PriceHistoryViewModel @Inject constructor(
    private val productDao: ProductDao,
    private val dao: PriceHistoryDao,
    private val repo: PriceHistoryRepository,
    @ApplicationContext private val ctx: Context
) : ViewModel() {

    val products: StateFlow<List<ProductEntity>> =
        productDao.observeAllActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedId = MutableStateFlow<String?>(null)
    val range = MutableStateFlow(RangeOption.D30)
    val customFrom = MutableStateFlow("")
    val customTo = MutableStateFlow("")
    val message = MutableStateFlow<String?>(null)

    private val request: Flow<Query> =
        combine(selectedId, range, customFrom, customTo, products) { id, r, f, t, list ->
            Query(id, list.firstOrNull { it.id == id }?.currency ?: "DZD", r, f, t)
        }.distinctUntilChanged()

    /** أسعار بعملة المنتج فقط: لا نخلط الدينار والأورو في رسم أو متوسط واحد. */
    val points: StateFlow<List<PricePoint>> =
        request
            .flatMapLatest { q ->
                val id = q.id
                val b = bounds(q.range, q.from, q.to)
                if (id == null || b == null) flowOf(emptyList<PricePoint>())
                else dao.observeBetween(id, q.currency, b.first, b.second).map { rows -> rows.map { PricePoint(it.recordedAt, it.priceMinor) } }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val otherCurrencyCount: StateFlow<Int> =
        request
            .flatMapLatest { q ->
                val b = bounds(q.range, q.from, q.to)
                if (q.id == null || b == null) flowOf(0) else dao.observeOtherCurrencyCount(q.id, q.currency, b.first, b.second)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val stats: StateFlow<PriceStats?> =
        points.map { PriceStatsCalculator.compute(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val rangeValid: StateFlow<Boolean> =
        combine(range, customFrom, customTo) { r, f, t -> r != RangeOption.CUSTOM || bounds(r, f, t) != null }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    init {
        viewModelScope.launch {
            val first = productDao.observeAllActive().first { it.isNotEmpty() }
            if (selectedId.value == null) selectedId.value = first.first().id
        }
    }

    fun select(id: String) { selectedId.value = id }
    fun setRange(r: RangeOption) { range.value = r }
    fun setFrom(s: String) { customFrom.value = s }
    fun setTo(s: String) { customTo.value = s }
    fun clearMessage() { message.value = null }

    fun addPrice(priceText: String, seller: String): Boolean {
        val product = products.value.firstOrNull { it.id == selectedId.value } ?: return false
        val minor = MoneyParser.toMinor(priceText)
        if (minor == null) { message.value = ctx.getString(R.string.err_amount); return false }
        viewModelScope.launch {
            repo.record(
                productId = product.id, priceMinor = minor, currency = product.currency,
                seller = seller.trim().ifBlank { null }, availability = product.availability,
                originalUrl = product.sourceUrl, origin = DataOrigin.MANUAL
            )
            message.value = ctx.getString(R.string.ph_saved)
        }
        return true
    }

    fun importCsv(uri: Uri) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            if (text == null) { message.value = ctx.getString(R.string.ph_import_failed); return@launch }
            val all = productDao.allActive()
            val result = PriceCsvParser.parse(
                text, productsByName = all.associate { it.name.trim().lowercase() to it.id },
                productIds = all.map { it.id }.toSet(),
                currencyById = all.associate { it.id to it.currency }
            )
            for (row in result.rows.sortedBy { it.timeMs }.take(20_000)) {
                repo.record(
                    productId = row.productId, priceMinor = row.priceMinor,
                    currency = row.currency,
                    sourceId = row.source, seller = row.seller, origin = DataOrigin.IMPORTED, at = row.timeMs
                )
            }
            message.value = ctx.getString(
                R.string.ph_import_result, result.rows.size, result.errors.size, result.errors.firstOrNull().orEmpty()
            )
        }
    }

    private fun bounds(r: RangeOption, from: String, to: String, now: Long = System.currentTimeMillis()): Pair<Long, Long>? {
        if (r != RangeOption.CUSTOM) return (now - r.durationMs!!) to now
        val zone = ZoneId.systemDefault()
        val f = runCatching { LocalDate.parse(Digits.normalize(from.trim())) }.getOrNull() ?: return null
        val t = runCatching { LocalDate.parse(Digits.normalize(to.trim())) }.getOrNull() ?: return null
        if (t.isBefore(f)) return null
        val start = f.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = t.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        return start to end
    }
}
