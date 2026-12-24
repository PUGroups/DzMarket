package com.dz.market.feature.calculator

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dz.market.R
import com.dz.market.core.database.entity.ExchangeRateEntity
import com.dz.market.core.database.entity.ProfitCalculationEntity
import com.dz.market.core.designsystem.DropdownField
import com.dz.market.domain.calculator.DecimalInput
import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.ProductKind
import com.dz.market.domain.model.RateType
import com.dz.market.domain.util.MoneyFormat
import java.text.DateFormat
import java.util.Date

@Composable
fun CalculatorScreen(vm: CalculatorViewModel = hiltViewModel()) {
    val tab by vm.tab.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.clearMessage() } }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            ScrollableTabRow(selectedTabIndex = tab.ordinal, edgePadding = 8.dp) {
                CalcTab.entries.forEach { t ->
                    Tab(selected = t == tab, onClick = { vm.selectTab(t) }, text = { Text(stringResource(tabLabel(t))) })
                }
            }
            when (tab) {
                CalcTab.PHYSICAL -> FormTab(vm, ProductKind.PHYSICAL)
                CalcTab.DIGITAL -> FormTab(vm, ProductKind.DIGITAL)
                CalcTab.RATES -> {
                    val current by vm.currentRates.collectAsStateWithLifecycle()
                    val history by vm.rateHistory.collectAsStateWithLifecycle()
                    RatesContent(current, history, vm::addRate)
                }
                CalcTab.SAVED -> {
                    val list by vm.savedList.collectAsStateWithLifecycle()
                    SavedContent(list, vm::open) { vm.delete(it) }
                }
            }
        }
    }
}

private fun tabLabel(t: CalcTab) = when (t) {
    CalcTab.PHYSICAL -> R.string.calc_tab_physical
    CalcTab.DIGITAL -> R.string.calc_tab_digital
    CalcTab.RATES -> R.string.calc_tab_rates
    CalcTab.SAVED -> R.string.calc_tab_saved
}

@Composable
private fun FormTab(vm: CalculatorViewModel, kind: ProductKind) {
    val form by remember(kind) { vm.form(kind) }.collectAsStateWithLifecycle(vm.currentForm(kind))
    val outcomes by vm.outcomes.collectAsStateWithLifecycle()
    val products by vm.productList.collectAsStateWithLifecycle()
    // key: كل حاسبة تحتفظ بموضع التمرير والنوافذ الخاصة بها
    key(kind) {
        CalculatorForm(
            form = form, outcome = outcomes[kind], products = products.filter { it.kind == kind },
            onChange = vm::update, onFill = vm::fillFrom, onReset = { vm.reset(kind) }, onSave = { vm.save(kind, it) }
        )
    }
}

@Composable
internal fun RatesContent(
    current: List<ExchangeRateEntity>, history: List<ExchangeRateEntity>,
    onAdd: (AppCurrency, RateType, String) -> Boolean
) {
    val foreign = remember { AppCurrency.entries.filter { it != AppCurrency.DZD } }
    var currency by remember { mutableStateOf(AppCurrency.EUR) }
    var type by remember { mutableStateOf(RateType.OFFICIAL) }
    var text by remember { mutableStateOf("") }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(stringResource(R.string.rate_note), style = MaterialTheme.typography.bodyMedium) }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DropdownField(stringResource(R.string.rate_currency), currency.name, foreign, { it.name }, { currency = it }, Modifier.weight(1f))
                        DropdownField(stringResource(R.string.rate_type), stringResource(type.labelRes), RateType.entries,
                            { stringResource(it.labelRes) }, { type = it }, Modifier.weight(1f))
                    }
                    NumberField(text, { text = it }, stringResource(R.string.rate_value, currency.name), null)
                    Button(onClick = { if (onAdd(currency, type, text)) text = "" }, enabled = text.isNotBlank()) {
                        Text(stringResource(R.string.rate_add))
                    }
                }
            }
        }
        item { Text(stringResource(R.string.rate_current), style = MaterialTheme.typography.titleMedium) }
        items(foreign.flatMap { c -> RateType.entries.map { c to it } }, key = { "${it.first}-${it.second}" }) { (c, t) ->
            val r = current.firstOrNull { it.currency == c && it.type == t }
            ValueRow("${c.name} · ${stringResource(t.labelRes)}", r?.let { rateText(it) } ?: stringResource(R.string.rate_unset))
        }
        if (history.isNotEmpty()) {
            item { Text(stringResource(R.string.rate_history), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            items(history, key = { it.id }) { r ->
                Column {
                    ValueRow("${r.currency.name} · ${stringResource(r.type.labelRes)}", rateText(r))
                    Text(fmt.format(Date(r.recordedAt)), style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

private fun rateText(r: ExchangeRateEntity) = DecimalInput.formatRate(r.dzdPerUnitE4) + " DZD"

@Composable
internal fun SavedContent(list: List<ProfitCalculationEntity>, onOpen: (ProfitCalculationEntity) -> Unit, onDelete: (Long) -> Unit) {
    var toDelete by remember { mutableStateOf<ProfitCalculationEntity?>(null) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
            Text(stringResource(R.string.calc_saved_empty), textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(stringResource(R.string.calc_saved_rates_note), style = MaterialTheme.typography.bodySmall) }
        items(list, key = { it.id }) { c ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(c.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(if (c.kind == ProductKind.PHYSICAL) R.string.calc_tab_physical else R.string.calc_tab_digital) +
                            " · " + fmt.format(Date(c.createdAt)),
                        style = MaterialTheme.typography.bodySmall
                    )
                    ValueRow(stringResource(if (c.kind == ProductKind.PHYSICAL) R.string.calc_r_total_net else R.string.calc_r_net),
                        MoneyFormat.format(c.netProfitMinor, c.currency.name), negative = c.netProfitMinor < 0)
                    c.marginPercent?.let { ValueRow(stringResource(R.string.calc_r_margin), percentText(it), negative = it < 0) }
                    Row {
                        TextButton(onClick = { onOpen(c) }) { Text(stringResource(R.string.calc_open)) }
                        TextButton(onClick = { toDelete = c }) {
                            Text(stringResource(R.string.calc_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
    toDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.calc_delete_title)) }, text = { Text(c.name) },
            confirmButton = { TextButton(onClick = { onDelete(c.id); toDelete = null }) { Text(stringResource(R.string.calc_delete)) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

/** القيمة دائماً من اليسار لليمين حتى تظهر إشارة السالب في مكانها داخل الواجهة العربية. */
@Composable
internal fun ValueRow(label: String, value: String, negative: Boolean = false, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            style = (if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall).copy(textDirection = TextDirection.Ltr),
            color = if (negative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}
