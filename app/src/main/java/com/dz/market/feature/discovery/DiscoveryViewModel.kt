package com.dz.market.feature.discovery

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dz.market.core.database.DiscoveryDao
import com.dz.market.core.database.MarketplaceDao
import com.dz.market.core.database.ProductDao
import com.dz.market.core.database.entity.DiscoveredListingEntity
import com.dz.market.core.database.entity.MarketplaceEntity
import com.dz.market.core.database.entity.ProductEntity
import com.dz.market.data.repository.PriceHistoryRepository
import com.dz.market.domain.model.DataOrigin
import com.dz.market.domain.model.DigitalCategory
import com.dz.market.domain.model.PhysicalCategory
import com.dz.market.domain.model.ProductKind
import com.dz.market.domain.quality.ListingQuality
import com.dz.market.feature.sourcemonitor.data.SourceMonitorDao
import com.dz.market.feature.sourcemonitor.data.createSource
import com.dz.market.feature.sourcemonitor.ui.SourceInput
import com.dz.market.feature.sourcemonitor.worker.SourceMonitorWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class DiscoveryViewModel @Inject constructor(
    private val discovery: DiscoveryDao,
    private val marketsDao: MarketplaceDao,
    private val monitor: SourceMonitorDao,
    private val products: ProductDao,
    private val prices: PriceHistoryRepository,
    @ApplicationContext private val ctx: Context
) : ViewModel() {

    val query = MutableStateFlow("")
    val sourceFilter = MutableStateFlow<String?>(null)

    val marketplaces: StateFlow<List<MarketplaceEntity>> =
        marketsDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listings: StateFlow<List<DiscoveredListingEntity>> =
        combine(discovery.observeRecent(), query, sourceFilter) { list, q, s ->
            val needle = q.trim().lowercase()
            list.filter { (s == null || it.marketplaceId == s) && (needle.isEmpty() || it.title.lowercase().contains(needle)) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setQuery(s: String) { query.value = s }
    fun setSource(id: String?) { sourceFilter.value = id }

    fun check(m: MarketplaceEntity) = viewModelScope.launch {
        monitor.sourcesOf(m.id).forEach { SourceMonitorWorker.runNow(ctx, it.sourceId) }
    }

    fun addPage(m: MarketplaceEntity, i: SourceInput) = viewModelScope.launch {
        val id = monitor.createSource(m.name, i.url, m.id, i.renderJs, i.waitSelector, i.itemCss, i.titleCss, i.priceCss)
        SourceMonitorWorker.runNow(ctx, id)
    }

    /** يحوّل منتجاً مكتشفاً إلى منتج للمستخدم مع أول سعر في سجل الأسعار (مصدره: مستورد). */
    fun addToProducts(l: DiscoveredListingEntity) = viewModelScope.launch {
        if (l.productId != null) return@launch
        val kind = marketplaces.value.firstOrNull { it.id == l.marketplaceId }?.kind ?: ProductKind.PHYSICAL
        val id = UUID.randomUUID().toString()
        // سعر لا يطابق صفحة الإعلان لا يُنسخ إلى منتجات المستخدم
        val price = l.priceMinor.takeIf { l.quality != ListingQuality.MISMATCH }
        products.upsert(
            ProductEntity(
                id = id, kind = kind, name = l.title.take(200),
                categoryKey = if (kind == ProductKind.DIGITAL) DigitalCategory.OTHER.key else PhysicalCategory.OTHER.key,
                brand = l.brand?.takeIf { kind == ProductKind.PHYSICAL },
                imageUrl = l.imageUrl, sellingPriceMinor = price, currency = l.currency,
                sourceUrl = l.url, availability = l.availability, dataOrigin = DataOrigin.IMPORTED
            )
        )
        price?.let {
            prices.record(
                productId = id, priceMinor = it, currency = l.currency, sourceId = l.sourceId, seller = l.seller,
                availability = l.availability, originalUrl = l.url, origin = DataOrigin.IMPORTED
            )
        }
        discovery.linkProduct(l.id, id)
    }
}
