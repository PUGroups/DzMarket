package com.dz.market.core.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.dz.market.R

// الرسوم في التطبيق زمنها من اليسار لليمين، فلا نعكس أيقونات الاتجاه في العربية (المعكوسة تبدو هابطة)
@Suppress("DEPRECATION")
enum class Dest(val route: String, @StringRes val title: Int, val icon: ImageVector, val inBottomBar: Boolean = false,
    /** اسم أقصر للشريط السفلي. */
    @StringRes val shortTitle: Int = title
) {
    Dashboard("dashboard", R.string.nav_dashboard, Icons.Default.Dashboard, true, R.string.tab_home),
    Physical("physical", R.string.nav_physical, Icons.Default.Inventory2, true, R.string.calc_tab_physical),
    Digital("digital", R.string.nav_digital, Icons.Default.Cloud, true, R.string.calc_tab_digital),
    Trending("trending", R.string.nav_trending, Icons.Default.TrendingUp, true),
    Discovery("discovery", R.string.nav_discovery, Icons.Default.Search),
    PriceHistory("price_history", R.string.nav_price_history, Icons.Default.ShowChart),
    Comparison("comparison", R.string.nav_comparison, Icons.AutoMirrored.Filled.CompareArrows),
    Suppliers("suppliers", R.string.nav_suppliers, Icons.Default.LocalShipping),
    Competition("competition", R.string.nav_competition, Icons.Default.Groups),
    Calculator("calculator", R.string.nav_calculator, Icons.Default.Calculate),
    Ai("ai", R.string.nav_ai, Icons.Default.SmartToy),
    Watchlists("watchlists", R.string.nav_watchlists, Icons.Default.Bookmarks),
    Notifications("notifications", R.string.nav_notifications, Icons.Default.Notifications, true, R.string.tab_alerts),
    Reports("reports", R.string.nav_reports, Icons.Default.Description),
    SourceMonitor("source_monitor", R.string.nav_source_monitor, Icons.Default.Sensors),
    Settings("settings", R.string.nav_settings, Icons.Default.Settings);

    companion object {
        val bottomBar = entries.filter { it.inBottomBar }
        fun fromRoute(route: String?) = entries.firstOrNull { it.route == route }
    }
}
