package com.dz.market.feature.sourcemonitor.ui

import com.dz.market.domain.util.Bidi
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dz.market.R
import com.dz.market.core.designsystem.*
import com.dz.market.feature.sourcemonitor.data.*
import com.dz.market.feature.sourcemonitor.domain.Finding
import com.dz.market.feature.sourcemonitor.domain.SourceInput
import com.dz.market.feature.sourcemonitor.worker.SourceMonitorWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class SourceMonitorViewModel @Inject constructor(
    private val dao: SourceMonitorDao, private val fetcher: SourceFetcher, @ApplicationContext private val ctx: Context
) : ViewModel() {
    val sources = dao.sources().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val events = dao.events().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** آخر الملاحظات لكل مصدر، من الأحدث. */
    val observations = dao.observationsSince(System.currentTimeMillis() - 60L * 24 * 3600 * 1000)
        .map { l -> l.groupBy { it.sourceId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    val goodsRules = dao.goodsRules().map { l -> l.associateBy { it.sourceId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    fun saveGoodsRule(r: SourceCategoryRuleEntity) = viewModelScope.launch { dao.upsertGoodsRule(r) }
    val paused = dao.pausedSourceIds().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun checkNow(id: String? = null) = SourceMonitorWorker.runNow(ctx, id)
    fun ack(e: ChangeEventEntity) = viewModelScope.launch { dao.acknowledge(e.sourceId, e.type, e.id) }
    fun addSource(i: SourceInput) = viewModelScope.launch {
        val id = dao.createSource(i, fetcher.marketIdFor(i.url))
        SourceMonitorWorker.runNow(ctx, id)
    }
    suspend fun preview(i: SourceInput) = fetcher.preview(i)
    /** المصدر المفتوح للتعديل مع قواعده المحفوظة. */
    val editing = MutableStateFlow<Pair<String, SourceInput>?>(null)
    fun edit(s: MonitoredSourceEntity) = viewModelScope.launch { editing.value = s.sourceId to dao.inputOf(s) }
    fun saveEdit(id: String, i: SourceInput) = viewModelScope.launch {
        editing.value = null
        if (dao.updateSource(id, i, fetcher::marketIdFor) && i.enabled) SourceMonitorWorker.runNow(ctx, id)
    }
}

@Composable
fun SourceMonitorScreen(vm: SourceMonitorViewModel = hiltViewModel()) {
    val sources by vm.sources.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val paused by vm.paused.collectAsStateWithLifecycle()
    val observations by vm.observations.collectAsStateWithLifecycle()
    val goodsRules by vm.goodsRules.collectAsStateWithLifecycle()
    val editing by vm.editing.collectAsStateWithLifecycle()
    var goodsFor by remember { mutableStateOf<String?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val fmt = remember { DateFormat.getDateTimeInstance() }

    Scaffold(floatingActionButton = {
        ExtendedFloatingActionButton(onClick = { showAdd = true }) { Text(stringResource(R.string.sm_add_source)) }
    }) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.sm_title_health), style = MaterialTheme.typography.titleLarge)
                    Button(onClick = { vm.checkNow() }) { Text(stringResource(R.string.sm_check_all)) }
                }
            }
            items(sources, key = { it.sourceId }) { s ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(s.name, style = MaterialTheme.typography.titleMedium)
                            Text("${s.healthScore}%", color = healthColor(s.healthScore))
                        }
                        LinearProgressIndicator(
                            progress = { s.healthScore / 100f }, color = healthColor(s.healthScore),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                        )
                        Text(Bidi.ltr(s.url), style = MaterialTheme.typography.bodySmall)
                        if (s.sourceId in paused)
                            Text(stringResource(R.string.sm_paused), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        Text(
                            s.lastCheckedAt?.let { stringResource(R.string.sm_last_checked, fmt.format(Date(it))) } ?: stringResource(R.string.sm_never),
                            style = MaterialTheme.typography.bodySmall
                        )
                        observations[s.sourceId]?.let { ObservationSummary(it) }
                        if (!s.enabled) Text(stringResource(R.string.src_disabled), style = MaterialTheme.typography.bodySmall)
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow {
                            TextButton(onClick = { vm.edit(s) }) { Text(stringResource(R.string.edit)) }
                            TextButton(onClick = { vm.checkNow(s.sourceId) }, enabled = s.enabled) { Text(stringResource(R.string.disc_check_now)) }
                            TextButton(onClick = { goodsFor = s.sourceId }) { Text(stringResource(R.string.goods_button)) }
                        }
                    }
                }
            }
            item { Text(stringResource(R.string.sm_log), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            items(events, key = { it.id }) { e ->
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (e.acknowledged) MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.errorContainer.copy(alpha = if (e.severity == "CRITICAL") 1f else 0.5f)
                    )
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(stringResource(severityRes(e.severity)) + " · " + Bidi.auto(sources.firstOrNull { it.sourceId == e.sourceId }?.name ?: e.sourceId) + " · " + fmt.format(Date(e.detectedAt)), style = MaterialTheme.typography.labelMedium)
                        Text(Finding.render(e.message) { id, a -> ctx.getString(id, *a) })
                        if (!e.acknowledged) TextButton(onClick = { vm.ack(e) }) { Text(stringResource(R.string.sm_ack)) }
                    }
                }
            }
        }
    }
    goodsFor?.let { id ->
        GoodsRuleDialog(goodsRules[id] ?: SourceCategoryRuleEntity(id), onDismiss = { goodsFor = null }) { vm.saveGoodsRule(it); goodsFor = null }
    }
    editing?.let { (id, i) -> key(id) { SourceDialog(i, isNew = false, onTry = vm::preview, onDismiss = { vm.editing.value = null }) { vm.saveEdit(id, it) } } }
    if (showAdd) SourceDialog(SourceInput(), onTry = vm::preview, onDismiss = { showAdd = false }) { vm.addSource(it); showAdd = false }
}

private fun severityRes(s: String) = when (s) { "CRITICAL" -> R.string.sev_critical; "MAJOR" -> R.string.sev_major; else -> R.string.sev_minor }
