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
import com.dz.market.R
import com.dz.market.core.datastore.SecretName
import com.dz.market.core.datastore.SecretStore
import com.dz.market.data.repository.DiscoveryRepository
import com.dz.market.data.repository.PriceHistoryRepository
import com.dz.market.domain.market.*
import com.dz.market.domain.model.DataOrigin
import com.dz.market.domain.model.DigitalCategory
import com.dz.market.domain.model.PhysicalCategory
import com.dz.market.domain.model.ProductKind
import com.dz.market.domain.quality.ListingQuality
import com.dz.market.feature.sourcemonitor.data.SourceMonitorDao
import com.dz.market.feature.sourcemonitor.data.createSource
import com.dz.market.feature.sourcemonitor.data.SourceFetcher
import com.dz.market.feature.sourcemonitor.domain.SourceInput
import com.dz.market.feature.sourcemonitor.worker.SourceMonitorWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class DiscoveryViewModel @Inject constructor(
    private val discovery: DiscoveryDao,
    private val marketsDao: MarketplaceDao,
    private val monitor: SourceMonitorDao, private val fetcher: SourceFetcher,
    private val products: ProductDao,
    private val prices: PriceHistoryRepository,
    private val repo: DiscoveryRepository, private val secrets: SecretStore, private val client: OkHttpClient,
    @ApplicationContext private val ctx: Context
) : ViewModel() {

    val query = MutableStateFlow("")
    val sourceFilter = MutableStateFlow<String?>(null)

    val marketplaces: StateFlow<List<MarketplaceEntity>> =
        marketsDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listings: StateFlow<List<DiscoveredListingEntity>> =
        combine(discovery.observeRecent(), query, sourceFilter) { list, q, s ->
            val needle = q.trim().lowercase()
            list.filter { (s == null || it.marketplaceId == s) && (needle.isEmpty() || it.title.lowercase().contains(needle) || TitleMatch.matches(q, it.title)) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** السعر المرجعي لما يكتبه المستخدم، من كل المتاجر مهما كان الموقع المختار. */
    val reference: StateFlow<ReferencePrice?> =
        combine(discovery.observeAll(), marketsDao.observeAll(), query) { all, m, q ->
            if (q.trim().length < 3) return@combine null
            val names = m.associate { it.id to it.name }
            ReferencePrices.compute(q, all.mapNotNull { l ->
                l.priceMinor?.takeIf { l.quality.trusted }?.let { SeenPrice(l.title, it, l.currency, names[l.marketplaceId] ?: l.sourceId, l.lastSeenAt, l.url) }
            }, System.currentTimeMillis())
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setQuery(s: String) { query.value = s }
    fun setSource(id: String?) { sourceFilter.value = id }

    fun check(m: MarketplaceEntity) = viewModelScope.launch {
        monitor.sourcesOf(m.id).forEach { SourceMonitorWorker.runNow(ctx, it.sourceId) }
    }

    val apiMessage = MutableStateFlow<String?>(null)

    /** بحث عبر Envato Market API الرسمي برمز المستخدم. النتائج تدخل «المنتجات المكتشفة» مثل أي مصدر. */
    fun searchEnvato(m: MarketplaceEntity, term: String) = viewModelScope.launch {
        val token = secrets.get(SecretName.ENVATO_TOKEN)
        if (token == null) { apiMessage.value = ctx.getString(R.string.env_no_token); return@launch }
        apiMessage.value = try {
            val url = EnvatoSearch.URL.toHttpUrl().newBuilder().addQueryParameter("term", term.trim()).addQueryParameter("site", m.id + ".net").addQueryParameter("page_size", "30").build()
            val (code, body) = withContext(Dispatchers.IO) {
                client.newCall(Request.Builder().url(url).header("Authorization", "Bearer $token").header("User-Agent", "DZMarketIntelligence/1.0 (personal market research app)").build())
                    .execute().use { it.code to it.body?.string().orEmpty() }
            }
            if (code != 200) ctx.getString(R.string.env_error, code)
            else {
                val found = EnvatoSearch.parse(body)
                repo.record("envato_" + m.id, m.id, found)
                if (found.isNotEmpty()) marketsDao.setStatus(m.id, "ACTIVE")
                ctx.getString(R.string.env_found, found.size)
            }
        } catch (e: IOException) { ctx.getString(R.string.ai_network) }
    }

    suspend fun preview(i: SourceInput) = fetcher.preview(i)

    fun addPage(m: MarketplaceEntity, i: SourceInput) = viewModelScope.launch {
        val id = monitor.createSource(i, m.id)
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
