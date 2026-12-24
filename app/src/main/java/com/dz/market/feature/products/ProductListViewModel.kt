package com.dz.market.feature.products

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dz.market.core.database.ProductDao
import com.dz.market.core.database.entity.ProductEntity
import com.dz.market.data.repository.ExchangeRateRepository
import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.ProductKind
import com.dz.market.domain.model.RateType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class ProductListState(val items: List<ProductEntity> = emptyList(), val total: Int = 0, val loading: Boolean = true)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProductListViewModel @Inject constructor(dao: ProductDao, rates: ExchangeRateRepository) : ViewModel() {
    private val kind = MutableStateFlow<ProductKind?>(null)
    val query = MutableStateFlow("")
    val category = MutableStateFlow<String?>(null)
    val sort = MutableStateFlow(ProductSort.NEWEST)

    val state: StateFlow<ProductListState> = combine(
        kind.filterNotNull().flatMapLatest { dao.observeActive(it) }, query, category, sort, rates.tables
    ) { list, q, c, s, tables ->
        // السعر الرسمي أولاً، ثم الموازي إن لم يُدخل المستخدم الرسمي. للفرز فقط.
        val toDzd = { p: ProductEntity ->
            val from = AppCurrency.fromCode(p.currency)
            val price = p.sellingPriceMinor
            if (from == null || price == null) null
            else RateType.entries.firstNotNullOfOrNull { tables[it]?.convert(price, from, AppCurrency.DZD) }
        }
        ProductListState(ProductFilter.apply(list, q, c, s, toDzd), list.size, false)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProductListState())

    fun setKind(k: ProductKind) { if (kind.value != k) { kind.value = k; category.value = null } }
    fun setQuery(s: String) { query.value = s }
    fun setCategory(key: String?) { category.value = key }
    fun setSort(s: ProductSort) { sort.value = s }
}
