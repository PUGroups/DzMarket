package com.dz.market.feature.pricehistory

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dz.market.R
import com.dz.market.core.designsystem.DropdownField
import com.dz.market.domain.util.*
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PriceHistoryScreen(vm: PriceHistoryViewModel = hiltViewModel()) {
    val products by vm.products.collectAsStateWithLifecycle()
    val selectedId by vm.selectedId.collectAsStateWithLifecycle()
    val range by vm.range.collectAsStateWithLifecycle()
    val from by vm.customFrom.collectAsStateWithLifecycle()
    val to by vm.customTo.collectAsStateWithLifecycle()
    val points by vm.points.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val rangeValid by vm.rangeValid.collectAsStateWithLifecycle()
    val otherCount by vm.otherCurrencyCount.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.clearMessage() } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importCsv(uri) }
    var showAdd by remember { mutableStateOf(false) }
    val product = products.firstOrNull { it.id == selectedId }
    val currency = product?.currency ?: "DZD"

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (product != null) FloatingActionButton(onClick = { showAdd = true }) {
                Icon(Icons.Default.Add, stringResource(R.string.ph_add_price))
            }
        }
    ) { pad ->
        if (products.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize().padding(24.dp), Alignment.Center) {
                Text(stringResource(R.string.ph_no_products), textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(
                Modifier.padding(pad),
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    DropdownField(
                        label = stringResource(R.string.ph_product), valueText = product?.name.orEmpty(),
                        options = products, optionLabel = { it.name }, onSelect = { vm.select(it.id) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RangeOption.entries.forEach { r ->
                            FilterChip(selected = r == range, onClick = { vm.setRange(r) }, label = { Text(stringResource(r.labelRes)) })
                        }
                    }
                }
                if (range == RangeOption.CUSTOM) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(from, vm::setFrom, label = { Text(stringResource(R.string.ph_from)) }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(to, vm::setTo, label = { Text(stringResource(R.string.ph_to)) }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        if (!rangeValid) Text(stringResource(R.string.ph_invalid_range), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (otherCount > 0) item {
                    Text(stringResource(R.string.ph_other_currency, otherCount, currency), style = MaterialTheme.typography.bodySmall)
                }
                val s = stats
                if (s == null) {
                    item { Text(stringResource(R.string.ph_no_data)) }
                } else {
                    item {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                PriceLineChart(points, s.anomalies.map { it.index }.toSet(), currency)
                            }
                        }
                    }
                    item { StatsCard(s, currency) }
                    if (s.anomalies.isNotEmpty()) {
                        item { Text(stringResource(R.string.ph_anomalies), style = MaterialTheme.typography.titleMedium) }
                        items(s.anomalies) { a -> AnomalyRow(a, currency) }
                    }
                }
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.ph_import_hint), style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = {
                                picker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/csv", "application/vnd.ms-excel"))
                            }) { Text(stringResource(R.string.ph_import_csv)) }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) AddPriceDialog(
        onDismiss = { showAdd = false },
        onConfirm = { price, seller -> if (vm.addPrice(price, seller)) showAdd = false }
    )
}

@Composable
private fun StatsCard(s: PriceStats, currency: String) {
    val date = remember { DateFormat.getDateInstance(DateFormat.SHORT) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatRow(R.string.ph_stat_count, s.count.toString())
            StatRow(R.string.ph_stat_min, MoneyFormat.format(s.min.priceMinor, currency) + "  " + date.format(Date(s.min.timeMs)))
            StatRow(R.string.ph_stat_max, MoneyFormat.format(s.max.priceMinor, currency) + "  " + date.format(Date(s.max.timeMs)))
            StatRow(R.string.ph_stat_avg, MoneyFormat.format(s.avgMinor, currency))
            s.changePercent?.let { StatRow(R.string.ph_stat_change, signed(it)) }
        }
    }
}

@Composable
private fun StatRow(label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label)); Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun AnomalyRow(a: Anomaly, currency: String) {
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    val pct = signed(a.changePercent ?: 0.0)
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(12.dp)) {
            Text(
                stringResource(
                    if (a.reason == AnomalyReason.JUMP) R.string.ph_anomaly_jump else R.string.ph_anomaly_outlier,
                    pct.removeSuffix("%")
                ),
                style = MaterialTheme.typography.titleSmall
            )
            Text(MoneyFormat.format(a.point.priceMinor, currency) + "  •  " + fmt.format(Date(a.point.timeMs)), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun signed(p: Double) = (if (p > 0) "+" else "") + String.format(Locale.US, "%.1f", p) + "%"

@Composable
private fun AddPriceDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var price by remember { mutableStateOf("") }
    var seller by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ph_add_price)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(price, { price = it }, label = { Text(stringResource(R.string.ph_price_field)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(seller, { seller = it }, label = { Text(stringResource(R.string.ph_seller_field)) }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(price, seller) }, enabled = price.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
