package com.dz.market.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dz.market.core.database.*
import com.dz.market.domain.model.ProductKind
import com.dz.market.feature.sourcemonitor.data.SourceMonitorDao
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class DashboardState(
    val physical: Int = 0, val digital: Int = 0, val watchlists: Int = 0, val unread: Int = 0,
    val sources: Int = 0, val avgHealth: Int = 100, val needAttention: Int = 0, val prices: Int = 0, val shops: Int = 0
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    products: ProductDao, watchlists: WatchlistDao, notifications: NotificationDao, sources: SourceMonitorDao, discovery: DiscoveryDao
) : ViewModel() {
    val state: StateFlow<DashboardState> = combine(
        products.observeCount(ProductKind.PHYSICAL),
        products.observeCount(ProductKind.DIGITAL),
        watchlists.observeCount(),
        notifications.observeUnreadCount(),
        sources.sources()
    ) { p, d, w, u, s ->
        DashboardState(
            physical = p, digital = d, watchlists = w, unread = u, sources = s.size,
            avgHealth = if (s.isEmpty()) 100 else s.map { it.healthScore }.average().toInt(),
            needAttention = s.count { it.healthScore < 40 }
        )
    }.let { base -> combine(base, discovery.observePricedCount(), discovery.observeShopCount()) { s, prices, shops -> s.copy(prices = prices, shops = shops) } }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardState())
}
