package com.dz.market.feature.sourcemonitor.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dz.market.R
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dz.market.feature.sourcemonitor.data.*
import com.dz.market.feature.sourcemonitor.worker.SourceMonitorWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class SourceMonitorViewModel @Inject constructor(
    private val dao: SourceMonitorDao, @ApplicationContext private val ctx: Context
) : ViewModel() {
    val sources = dao.sources().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val events = dao.events().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun checkNow(id: String? = null) = SourceMonitorWorker.runNow(ctx, id)
    fun ack(id: Long) = viewModelScope.launch { dao.acknowledge(id) }
    fun addSource(name: String, url: String, css: String, price: Boolean, renderJs: Boolean, waitSel: String) = viewModelScope.launch {
        // الاسم العربي لا يصلح معرّفاً، لذلك نضيف جزءاً عشوائياً لمنع التصادم
        val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "src" }
        val id = slug + "_" + java.util.UUID.randomUUID().toString().take(6)
        dao.upsertSource(MonitoredSourceEntity(id, name, url, renderJs = renderJs, waitSelector = waitSel.trim().ifBlank { null }))
        if (css.isNotBlank()) dao.insertRule(SelectorRuleEntity(sourceId = id, name = "items", css = css,
            type = if (price) com.dz.market.feature.sourcemonitor.domain.ValueType.PRICE else com.dz.market.feature.sourcemonitor.domain.ValueType.TEXT))
        SourceMonitorWorker.runNow(ctx, id)
    }
}

@Composable
fun SourceMonitorScreen(vm: SourceMonitorViewModel = hiltViewModel()) {
    val sources by vm.sources.collectAsState()
    val events by vm.events.collectAsState()
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(floatingActionButton = { ExtendedFloatingActionButton(onClick = { showAdd = true }) { Text("إضافة مصدر") } }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("صحة المصادر", style = MaterialTheme.typography.titleLarge)
                    Button(onClick = { vm.checkNow() }) { Text("فحص الكل") }
                }
            }
            items(sources, key = { it.sourceId }) { s ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(s.name, style = MaterialTheme.typography.titleMedium)
                            Text("${s.healthScore}%", color = healthColor(s.healthScore))
                        }
                        LinearProgressIndicator(progress = { s.healthScore / 100f }, color = healthColor(s.healthScore), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                        Text(s.lastCheckedAt?.let { "آخر فحص: " + DateFormat.getDateTimeInstance().format(Date(it)) } ?: "لم يُفحص بعد", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { vm.checkNow(s.sourceId) }) { Text("افحص الآن") }
                    }
                }
            }
            item { Text("سجل التغييرات", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            items(events, key = { it.id }) { e ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = if (e.acknowledged) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.errorContainer.copy(alpha = if (e.severity == "CRITICAL") 1f else 0.5f))) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${e.severity} • ${e.type} • ${e.sourceId}", style = MaterialTheme.typography.labelMedium)
                        Text(e.message)
                        if (!e.acknowledged) TextButton(onClick = { vm.ack(e.id) }) { Text("تم الاطلاع") }
                    }
                }
            }
        }
    }
    if (showAdd) AddSourceDialog({ showAdd = false }) { n, u, c, p, r, w -> vm.addSource(n, u, c, p, r, w); showAdd = false }
}

@Composable
private fun AddSourceDialog(onDismiss: () -> Unit, onAdd: (String, String, String, Boolean, Boolean, String) -> Unit) {
    var name by remember { mutableStateOf("") }; var url by remember { mutableStateOf("") }
    var css by remember { mutableStateOf("") }; var price by remember { mutableStateOf(true) }
    var render by remember { mutableStateOf(false) }; var wait by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onAdd(name, url, css, price, render, wait) },
                enabled = name.isNotBlank() && (url.startsWith("https://") || url.startsWith("http://"))) { Text(stringResource(R.string.src_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.src_add_title)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.src_name)) })
            OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.src_url)) })
            OutlinedTextField(css, { css = it }, label = { Text(stringResource(R.string.src_selector)) })
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Checkbox(price, { price = it }); Text(stringResource(R.string.src_value_is_price)) }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Checkbox(render, { render = it }); Text(stringResource(R.string.src_render_js)) }
            if (render) {
                OutlinedTextField(wait, { wait = it }, label = { Text(stringResource(R.string.src_wait_selector)) })
                Text(stringResource(R.string.src_render_note), style = MaterialTheme.typography.bodySmall)
            }
        } })
}

private fun healthColor(h: Int) = when { h >= 80 -> Color(0xFF2E7D32); h >= 40 -> Color(0xFFF9A825); else -> Color(0xFFC62828) }
