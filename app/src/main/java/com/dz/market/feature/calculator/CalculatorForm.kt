package com.dz.market.feature.calculator

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dz.market.R
import com.dz.market.core.database.entity.ProductEntity
import com.dz.market.core.designsystem.DropdownField
import com.dz.market.domain.calculator.*
import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.ProductKind
import com.dz.market.domain.model.RateType
import com.dz.market.domain.util.MoneyFormat
import java.util.Locale

/** نموذج بلا حالة خارجية: يُختبر مباشرة دون Hilt. */
@Composable
internal fun CalculatorForm(
    form: CalcForm, outcome: CalcOutcome?, products: List<ProductEntity>,
    onChange: (CalcForm) -> Unit, onFill: (ProductEntity) -> Unit, onReset: () -> Unit, onSave: (String) -> Unit
) {
    val invalid = (outcome as? CalcOutcome.Invalid)?.fields.orEmpty()
    var saving by remember { mutableStateOf(false) }
    val full = Modifier.fillMaxWidth()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (products.isNotEmpty())
            DropdownField(stringResource(R.string.calc_from_product), "…", products, { it.name }, onFill, full)
        Row(full, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DropdownField(stringResource(R.string.calc_output), form.output.name, AppCurrency.entries, { it.name },
                { onChange(form.withOutput(it)) }, Modifier.weight(1f))
            DropdownField(stringResource(R.string.calc_rate_type), stringResource(form.rateType.labelRes), RateType.entries,
                { stringResource(it.labelRes) }, { onChange(form.copy(rateType = it)) }, Modifier.weight(1f))
        }

        Section(R.string.calc_money_section)
        MoneyField.entries.filter { it.kind == form.kind }.forEach { f ->
            val m = form.money(f)
            NumberField(
                m.text, { onChange(form.copy(money = form.money + (f to m.copy(text = it)))) }, stringResource(f.labelRes),
                if (f in invalid) stringResource(R.string.calc_err_amount) else null
            ) { CurrencyButton(m.currency) { c -> onChange(form.copy(money = form.money + (f to m.copy(currency = c)))) } }
        }

        Section(R.string.calc_percent_section)
        PercentField.entries.filter { it.kind == form.kind }.forEach { f ->
            NumberField(form.percent(f), { onChange(form.copy(percents = form.percents + (f to it))) }, stringResource(f.labelRes),
                if (f in invalid) stringResource(R.string.calc_err_percent) else null)
        }
        CountField.entries.filter { it.kind == form.kind }.forEach { f ->
            NumberField(form.count(f), { onChange(form.copy(counts = form.counts + (f to it))) }, stringResource(f.labelRes),
                if (f in invalid) stringResource(R.string.calc_err_count) else null, placeholder = f.default.toString())
        }

        Section(R.string.calc_results)
        ResultCard(form, outcome)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { saving = true }, enabled = outcome is CalcOutcome.Physical || outcome is CalcOutcome.Digital) {
                Text(stringResource(R.string.calc_save))
            }
            TextButton(onClick = onReset) { Text(stringResource(R.string.calc_reset)) }
        }
    }
    if (saving) SaveDialog(onDismiss = { saving = false }) { saving = false; onSave(it) }
}

/** تغيير عملة النتيجة يغيّر معه عملة الحقول الفارغة فقط، ولا يمس مبلغاً كتبه المستخدم. */
internal fun CalcForm.withOutput(c: AppCurrency) = copy(output = c, money = money.filterValues { it.text.isNotBlank() })

@Composable
private fun Section(label: Int) =
    Text(stringResource(label), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))

@Composable
internal fun NumberField(
    value: String, onChange: (String) -> Unit, label: String, error: String?,
    placeholder: String? = null, trailing: (@Composable () -> Unit)? = null
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        isError = error != null, supportingText = error?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } }, trailingIcon = trailing,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CurrencyButton(current: AppCurrency, onSelect: (AppCurrency) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text(current.name) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            AppCurrency.entries.forEach { c -> DropdownMenuItem(text = { Text(c.name) }, onClick = { open = false; onSelect(c) }) }
        }
    }
}

@Composable
private fun ResultCard(form: CalcForm, outcome: CalcOutcome?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (outcome) {
                null, CalcOutcome.Incomplete -> Text(stringResource(
                    if (form.kind == ProductKind.PHYSICAL) R.string.calc_incomplete_physical else R.string.calc_incomplete_digital))
                is CalcOutcome.Invalid -> Text(stringResource(R.string.calc_invalid), color = MaterialTheme.colorScheme.error)
                is CalcOutcome.MissingRates -> Text(
                    stringResource(R.string.calc_missing_rates, outcome.currencies.joinToString { it.name }, stringResource(form.rateType.labelRes)),
                    color = MaterialTheme.colorScheme.error
                )
                is CalcOutcome.Physical -> PhysicalRows(outcome.result, form.output.name)
                is CalcOutcome.Digital -> DigitalRows(outcome.result, form.output.name)
            }
        }
    }
}

@Composable
private fun PhysicalRows(r: PhysicalResult, c: String) {
    Money(R.string.calc_r_net_order, r.netProfitMinor, c, strong = true)
    Percent(R.string.calc_r_margin, r.marginPercent)
    Percent(R.string.calc_r_success, r.successPercent)
    Money(R.string.calc_r_revenue, r.revenueMinor, c)
    Money(R.string.calc_r_gross, r.grossProfitMinor, c)
    Money(R.string.calc_r_break_even, r.breakEvenPriceMinor, c)
    Money(R.string.calc_r_max_ads, r.maxAdvertisingMinor, c)
    HorizontalDivider()
    Money(R.string.calc_r_total_revenue, r.totalRevenueMinor, c)
    Money(R.string.calc_r_total_net, r.totalNetProfitMinor, c, strong = true)
    Text(stringResource(R.string.calc_estimate_note), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun DigitalRows(r: DigitalResult, c: String) {
    Money(R.string.calc_r_net, r.netProfitMinor, c, strong = true)
    Percent(R.string.calc_r_margin, r.marginPercent)
    Money(R.string.calc_r_gross_sales, r.grossSalesMinor, c)
    Money(R.string.calc_r_net_sales, r.netSalesMinor, c)
    Money(R.string.calc_r_gross, r.grossProfitMinor, c)
    Money(R.string.calc_r_break_even, r.breakEvenPriceMinor, c)
    Money(R.string.calc_r_max_marketing, r.maxMarketingMinor, c)
    HorizontalDivider()
    Money(R.string.calc_r_mrr, r.mrrMinor, c)
    Money(R.string.calc_r_arr, r.arrMinor, c)
    Text(stringResource(R.string.calc_estimate_note), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Money(label: Int, minor: Long?, currency: String, strong: Boolean = false) =
    ValueRow(stringResource(label), minor?.let { MoneyFormat.format(it, currency) } ?: stringResource(R.string.calc_r_none),
        negative = (minor ?: 0) < 0, strong = strong)

@Composable
private fun Percent(label: Int, value: Double?) =
    ValueRow(stringResource(label), value?.let(::percentText) ?: stringResource(R.string.calc_r_none), negative = (value ?: 0.0) < 0)

internal fun percentText(v: Double): String = String.format(Locale.US, "%.1f%%", v)

@Composable
private fun SaveDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.calc_save)) },
        text = { OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.calc_save_name)) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
