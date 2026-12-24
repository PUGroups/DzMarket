package com.dz.market.core.navigation

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.dz.market.R
import com.dz.market.feature.trends.TrendsScreen
import com.dz.market.feature.comparison.ComparisonScreen
import com.dz.market.feature.suppliers.SuppliersScreen
import com.dz.market.feature.competition.CompetitionScreen
import com.dz.market.feature.aiassistant.AiScreen
import com.dz.market.feature.watchlists.WatchlistsScreen
import com.dz.market.feature.notifications.NotificationsScreen
import com.dz.market.feature.reports.ReportsScreen
import com.dz.market.feature.settings.SettingsScreen
import com.dz.market.domain.model.ProductKind
import com.dz.market.domain.util.SharedListing
import com.dz.market.feature.calculator.CalculatorScreen
import com.dz.market.feature.dashboard.DashboardScreen
import com.dz.market.feature.digitalproducts.DigitalProductsScreen
import com.dz.market.feature.discovery.DiscoveryScreen
import com.dz.market.feature.physicalproducts.PhysicalProductsScreen
import com.dz.market.feature.pricehistory.PriceHistoryScreen
import com.dz.market.feature.products.ProductEditScreen
import com.dz.market.feature.sourcemonitor.ui.SourceMonitorScreen
import kotlinx.coroutines.launch

private const val EDIT_PREFIX = "product_edit"
private val EDIT_EXTRAS = listOf("id", "url", "name", "price", "currency")
private val EDIT_ROUTE = "$EDIT_PREFIX/{kind}?" + EDIT_EXTRAS.joinToString("&") { "$it={$it}" }

@Composable
fun DzMarketApp(shared: SharedListing? = null, onSharedHandled: () -> Unit = {}) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val isEdit = route?.startsWith(EDIT_PREFIX) == true
    val selected = Dest.fromRoute(route)
    val titleRes = selected?.title ?: R.string.product_form_title

    val go: (Dest) -> Unit = { d ->
        nav.navigate(d.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val openEdit: (ProductKind, String?) -> Unit = { k, id ->
        nav.navigate("$EDIT_PREFIX/${k.name}" + (id?.let { "?id=$it" } ?: ""))
    }

    // entry يصبح غير null بعد إنشاء خريطة التنقل؛ قبل ذلك لا يمكن الانتقال
    LaunchedEffect(shared, entry != null) {
        if (shared != null && entry != null) {
            val args = listOf("url" to shared.url, "name" to shared.title, "price" to shared.price, "currency" to shared.currency)
                .filter { !it.second.isNullOrEmpty() }.joinToString("&") { (k, v) -> "$k=${Uri.encode(v)}" }
            nav.navigate("$EDIT_PREFIX/${ProductKind.PHYSICAL.name}?$args")
            onSharedHandled()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            PermanentNavigationDrawer(drawerContent = {
                PermanentDrawerSheet(Modifier.width(280.dp)) { DrawerItems(selected, go) }
            }) {
                Scaffold(topBar = { Bar(titleRes, isEdit, { nav.popBackStack() }, null) }) { pad ->
                    DzNavHost(nav, go, openEdit, Modifier.padding(pad).consumeWindowInsets(pad))
                }
            }
        } else {
            val drawer = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            ModalNavigationDrawer(drawerState = drawer, drawerContent = {
                ModalDrawerSheet { DrawerItems(selected) { d -> scope.launch { drawer.close() }; go(d) } }
            }) {
                Scaffold(
                    topBar = { Bar(titleRes, isEdit, { nav.popBackStack() }, { scope.launch { drawer.open() } }) },
                    bottomBar = {
                        if (!isEdit) NavigationBar {
                            Dest.bottomBar.forEach { d ->
                                NavigationBarItem(
                                    selected = selected == d, onClick = { go(d) },
                                    icon = { Icon(d.icon, null) },
                                    label = { Text(stringResource(d.shortTitle), maxLines = 1) })
                            }
                        }
                    }
                ) { pad -> DzNavHost(nav, go, openEdit, Modifier.padding(pad).consumeWindowInsets(pad)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Bar(titleRes: Int, isEdit: Boolean, onBack: () -> Unit, onMenu: (() -> Unit)?) {
    TopAppBar(
        title = { Text(stringResource(titleRes)) },
        navigationIcon = {
            if (isEdit) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.nav_back)) }
            else if (onMenu != null) IconButton(onClick = onMenu) { Icon(Icons.Default.Menu, stringResource(R.string.nav_menu)) }
        }
    )
}

@Composable
private fun DrawerItems(current: Dest?, onClick: (Dest) -> Unit) {
    // 16 وجهة لا تتسع لشاشة هاتف: القائمة تُمرَّر
    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        Row(Modifier.padding(horizontal = 28.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.ic_logo), null, Modifier.size(48.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
        }
        Dest.entries.forEach { d ->
            NavigationDrawerItem(
                label = { Text(stringResource(d.title)) },
                icon = { Icon(d.icon, null) },
                selected = d == current, onClick = { onClick(d) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}

@Composable
private fun DzNavHost(
    nav: NavHostController, go: (Dest) -> Unit,
    openEdit: (ProductKind, String?) -> Unit, modifier: Modifier
) {
    NavHost(nav, startDestination = Dest.Dashboard.route, modifier = modifier) {
        Dest.entries.forEach { d ->
            composable(d.route) {
                when (d) {
                    Dest.Dashboard -> DashboardScreen(onNavigate = go)
                    Dest.Physical -> PhysicalProductsScreen(openEdit)
                    Dest.Digital -> DigitalProductsScreen(openEdit)
                    Dest.PriceHistory -> PriceHistoryScreen()
                    Dest.Discovery -> DiscoveryScreen()
                    Dest.Calculator -> CalculatorScreen()
                    Dest.SourceMonitor -> SourceMonitorScreen()
                    Dest.Trending -> TrendsScreen()
                    Dest.Comparison -> ComparisonScreen()
                    Dest.Suppliers -> SuppliersScreen()
                    Dest.Competition -> CompetitionScreen()
                    Dest.Ai -> AiScreen()
                    Dest.Watchlists -> WatchlistsScreen()
                    Dest.Notifications -> NotificationsScreen()
                    Dest.Reports -> ReportsScreen()
                    Dest.Settings -> SettingsScreen()
                }
            }
        }
        composable(
            EDIT_ROUTE,
            arguments = listOf(navArgument("kind") { type = NavType.StringType }) +
                EDIT_EXTRAS.map { navArgument(it) { type = NavType.StringType; nullable = true; defaultValue = null } }
        ) { ProductEditScreen(onDone = { nav.popBackStack() }) }
    }
}
