package com.dz.market.feature.calculator

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dz.market.R
import com.dz.market.core.database.entity.ExchangeRateEntity
import com.dz.market.core.datastore.RatesState
import com.dz.market.core.datastore.SettingsStore
import com.dz.market.data.repository.ExchangeRateRepository
import com.dz.market.data.repository.RatesUpdater
import com.dz.market.domain.calculator.AwrasRates
import com.dz.market.domain.calculator.DecimalInput
import com.dz.market.domain.calculator.RateGap
import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.RateType
import com.dz.market.domain.util.Bidi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

private val columns = listOf(RateType.PARALLEL, RateType.OFFICIAL)
private val foreign = listOf(AppCurrency.EUR, AppCurrency.USD)
private typealias RateKey = Pair<AppCurrency, RateType>

@HiltViewModel
class RatesViewModel @Inject constructor(private val rates: ExchangeRateRepository, private val updater: RatesUpdater, private val settings: SettingsStore) : ViewModel() {
    val current = rates.current.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val state = settings.rates.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RatesState())
    val busy = MutableStateFlow(false)
    val failed = MutableStateFlow(false)
    /** تعديل يدوي: يتوقف التحديث التلقائي إلا إن أبقاه المستخدم مفعّلاً. */
    fun save(changed: Map<RateKey, Long>, auto: Boolean) = viewModelScope.launch {
        changed.forEach { (k, v) -> rates.add(k.first, k.second, v) }
        settings.saveRates(RatesState(auto, if (changed.isEmpty()) state.value.publishedAt else 0))
        if (auto) refresh()
    }
    fun refresh() {
        if (busy.value) return
        busy.value = true; failed.value = false
        viewModelScope.launch { try { failed.value = !updater.update() } finally { busy.value = false } }
    }
}

/** اليورو والدولار بسعر السكوار وسعر البنك جنباً إلى جنب، مع زر تعديل. */
@Composable
fun RatesCard(vm: RatesViewModel = hiltViewModel()) {
    val current by vm.current.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle(); val busy by vm.busy.collectAsStateWithLifecycle(); val failed by vm.failed.collectAsStateWithLifecycle()
    var edit by remember { mutableStateOf(false) }
    val fmt = remember { DateFormat.getDateInstance(DateFormat.SHORT) }; val full = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    val uri = LocalUriHandler.current
    fun rate(c: AppCurrency, t: RateType) = current.firstOrNull { it.currency == c && it.type == t }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.calc_tab_rates), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { edit = true }) { Text(stringResource(R.string.rates_edit)) }
            }
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(0.7f))
                columns.forEach { Text(stringResource(it.labelRes), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
            }
            foreign.forEach { c ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(Bidi.ltr("1 ${c.name}"), Modifier.weight(0.7f), style = MaterialTheme.typography.titleSmall)
                    columns.forEach { t ->
                        val r = rate(c, t)
                        Text(r?.let { Bidi.ltr(DecimalInput.formatRate(it.dzdPerUnitE4) + " DZD") } ?: stringResource(R.string.rate_unset), Modifier.weight(1f), textAlign = TextAlign.Center,
                            style = if (r == null) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium)
                    }
                }
                RateGap.percent(rate(c, RateType.PARALLEL)?.dzdPerUnitE4, rate(c, RateType.OFFICIAL)?.dzdPerUnitE4)?.let {
                    Text(stringResource(R.string.rates_gap, Bidi.ltr(c.name), Bidi.ltr(String.format(Locale.US, "%+.1f%%", it))), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (state.publishedAt > 0) Text(stringResource(R.string.rates_source, full.format(Date(state.publishedAt))), Modifier.clickable(role = Role.Button) { runCatching { uri.openUri(AwrasRates.URL) } }, style = MaterialTheme.typography.bodySmall)
            // الأقدم بين الأسعار: سعر قديم يفسد الحساب بصمت
            else Text(if (current.isEmpty()) stringResource(R.string.rate_note) else stringResource(R.string.rates_date, fmt.format(Date(current.minOf { it.recordedAt }))), style = MaterialTheme.typography.bodySmall)
            if (failed) Text(stringResource(R.string.rates_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (state.auto != false) TextButton(vm::refresh, enabled = !busy) { Text(stringResource(if (busy) R.string.rates_updating else R.string.rates_update)) }
        }
    }
    if (edit) RatesDialog(current, state.auto ?: false, { edit = false }) { c, a -> vm.save(c, a); edit = false }
}

@Composable
private fun RatesDialog(current: List<ExchangeRateEntity>, autoNow: Boolean, onDismiss: () -> Unit, onSave: (Map<RateKey, Long>, Boolean) -> Unit) {
    val old = remember { current.associate { (it.currency to it.type) to it.dzdPerUnitE4 } }
    var text by remember { mutableStateOf(old.mapValues { DecimalInput.formatRate(it.value) }) }
    var auto by remember { mutableStateOf(autoNow) }
    val parsed = text.filterValues { it.isNotBlank() }.mapValues { DecimalInput.rateE4(it.value) }
    // سعر محفوظ لا يُمحى بتفريغ خانته: التاريخ إضافة فقط
    fun bad(k: RateKey) = if (text[k].isNullOrBlank()) k in old else parsed[k] == null
    val keys = foreign.flatMap { c -> columns.map { c to it } }
    val changed = parsed.mapNotNull { (k, v) -> v?.takeIf { it != old[k] }?.let { k to it } }.toMap()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rates_edit_title)) },
        confirmButton = { TextButton(onClick = { onSave(changed, auto) }, enabled = (changed.isNotEmpty() || auto != autoNow) && keys.none(::bad)) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                keys.forEach { k ->
                    OutlinedTextField(text[k].orEmpty(), { text = text + (k to it); auto = false }, Modifier.fillMaxWidth(), isError = bad(k), singleLine = true,
                        label = { Text(k.first.name + " · " + stringResource(k.second.labelRes)) }, suffix = { Text("DZD") },
                        supportingText = if (bad(k)) ({ Text(stringResource(R.string.rate_invalid)) }) else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                Row(Modifier.fillMaxWidth().toggleable(auto, role = Role.Switch) { auto = it }, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.rates_auto), Modifier.weight(1f)); Switch(auto, null)
                }
                Text(stringResource(R.string.rates_edit_note), style = MaterialTheme.typography.bodySmall)
            }
        }
    )
}
