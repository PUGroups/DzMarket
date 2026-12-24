package com.dz.market.feature.trends

import com.dz.market.domain.util.Bidi
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dz.market.R
import com.dz.market.core.database.DiscoveryDao
import com.dz.market.core.designsystem.*
import com.dz.market.domain.market.*
import com.dz.market.domain.model.PhysicalCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.map
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class TrendsViewModel @Inject constructor(dao: DiscoveryDao) : ViewModel() {
    val report = stateOf(dao.observeAll().map { l -> TrendCalculator.compute(l.map { SeenListing(it.id, it.title, it.firstSeenAt, it.changePercent, it.lastSeenAt) }, System.currentTimeMillis()) }, null)
}

@Composable
fun TrendsScreen(vm: TrendsViewModel = hiltViewModel()) {
    val r by vm.report.collectAsStateWithLifecycle(); val open = rememberOpener(); var term by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(stringResource(R.string.tr_note), style = MaterialTheme.typography.bodySmall) }
        item { Text(stringResource(R.string.tr_categories), style = MaterialTheme.typography.titleMedium) }
        val rep = r
        if (rep == null || !rep.enoughHistory) item { Text(stringResource(R.string.tr_wait)) }
        else if (rep.categories.isEmpty()) item { Text(stringResource(R.string.tr_none)) }
        else items(rep.categories) { c ->
            InfoRow(PhysicalCategory.entries.firstOrNull { it.key == c.categoryKey }?.let { stringResource(it.labelRes) } ?: c.categoryKey, stringResource(R.string.tr_weeks, c.recent, c.before))
        }
        if (rep != null && rep.drops.isNotEmpty()) {
            item { Text(stringResource(R.string.tr_drops), style = MaterialTheme.typography.titleMedium) }
            items(rep.drops, key = { it.id }) { InfoRow(Bidi.auto(it.title.take(80)), Bidi.ltr(String.format(Locale.US, "%.1f%%", it.changePercent))) }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.tr_google)); TextInput(term, { term = it }, R.string.tr_term)
                    OutlinedButton({ open("https://trends.google.com/trends/explore?geo=DZ&q=" + Uri.encode(term.trim())) }, enabled = term.isNotBlank()) { Text(stringResource(R.string.tr_open)) }
                }
            }
        }
    }
}
