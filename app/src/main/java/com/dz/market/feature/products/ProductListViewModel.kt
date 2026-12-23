package com.dz.market.feature.products

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dz.market.core.database.ProductDao
import com.dz.market.core.database.entity.ProductEntity
import com.dz.market.domain.model.ProductKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class ProductListState(val items: List<ProductEntity> = emptyList(), val total: Int = 0, val loading: Boolean = true)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProductListViewModel @Inject constructor(dao: ProductDao) : ViewModel() {
    private val kind = MutableStateFlow<ProductKind?>(null)
    val query = MutableStateFlow("")
    val category = MutableStateFlow<String?>(null)
    val sort = MutableStateFlow(ProductSort.NEWEST)

    val state: StateFlow<ProductListState> = combine(
        kind.filterNotNull().flatMapLatest { dao.observeActive(it) }, query, category, sort
    ) { list, q, c, s -> ProductListState(ProductFilter.apply(list, q, c, s), list.size, false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProductListState())

    fun setKind(k: ProductKind) { if (kind.value != k) { kind.value = k; category.value = null } }
    fun setQuery(s: String) { query.value = s }
    fun setCategory(key: String?) { category.value = key }
    fun setSort(s: ProductSort) { sort.value = s }
}
