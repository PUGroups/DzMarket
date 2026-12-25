package com.dz.market.feature.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dz.market.R
import com.dz.market.core.designsystem.*
import com.dz.market.core.navigation.Dest
import com.dz.market.feature.calculator.RatesCard

@Composable
fun DashboardScreen(onNavigate: (Dest) -> Unit, vm: DashboardViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PriceSearchCard(s) { onNavigate(Dest.Discovery) } }
        item { RatesCard() }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(R.string.dash_physical, s.physical, Modifier.weight(1f)) { onNavigate(Dest.Physical) }
                StatCard(R.string.dash_digital, s.digital, Modifier.weight(1f)) { onNavigate(Dest.Digital) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(R.string.dash_watchlists, s.watchlists, Modifier.weight(1f)) { onNavigate(Dest.Watchlists) }
                StatCard(R.string.dash_unread, s.unread, Modifier.weight(1f)) { onNavigate(Dest.Notifications) }
            }
        }
        item { SourcesCard(s) { onNavigate(Dest.SourceMonitor) } }
    }
}

/** أهم ما في التطبيق: كم سعر أي منتج الآن في المتاجر؟ */
@Composable
private fun PriceSearchCard(s: DashboardState, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Search, null)
            Column {
                Text(stringResource(R.string.dash_price_search), style = MaterialTheme.typography.titleMedium)
                Text(if (s.prices == 0) stringResource(R.string.dash_price_empty) else stringResource(R.string.dash_price_basis, s.prices, s.shops), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun StatCard(label: Int, value: Int, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(value.toString(), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SourcesCard(s: DashboardState, onClick: () -> Unit) {
    val color = healthColor(s.avgHealth)
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.dash_sources), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            if (s.sources == 0) {
                Text(stringResource(R.string.dash_sources_empty))
            } else {
                LinearProgressIndicator(progress = { s.avgHealth / 100f }, color = color, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.dash_sources_summary, s.avgHealth, s.needAttention))
            }
        }
    }
}
