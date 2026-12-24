package com.dz.market.feature.products

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dz.market.R
import com.dz.market.core.designsystem.DropdownField
import com.dz.market.domain.model.*

@Composable
fun ProductEditScreen(onDone: () -> Unit, vm: ProductEditViewModel = hiltViewModel()) {
    val form by vm.form.collectAsStateWithLifecycle()
    val errors by vm.errors.collectAsStateWithLifecycle()
    val kind = vm.kind
    val digital = kind == ProductKind.DIGITAL
    var confirmArchive by remember { mutableStateOf(false) }
    val full = Modifier.fillMaxWidth()
    val none = stringResource(R.string.label_unknown)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Field(R.string.field_name, form.name, { v -> vm.update { it.copy(name = v) } },
            error = FormError.NAME_REQUIRED in errors, errorText = R.string.err_name_required)

        val cats = Categories.options(kind)
        DropdownField(
            label = stringResource(R.string.field_category),
            valueText = cats.firstOrNull { it.key == form.categoryKey }?.let { stringResource(it.labelRes) } ?: form.categoryKey,
            options = cats, optionLabel = { stringResource(it.labelRes) },
            onSelect = { c -> vm.update { it.copy(categoryKey = c.key) } }, modifier = full
        )

        if (!digital) {
            Field(R.string.field_brand, form.brand, { v -> vm.update { it.copy(brand = v) } })
            Field(R.string.field_model, form.model, { v -> vm.update { it.copy(model = v) } })
        } else {
            Field(R.string.field_vendor, form.vendor, { v -> vm.update { it.copy(vendor = v) } })
        }
        Field(R.string.field_image_url, form.imageUrl, { v -> vm.update { it.copy(imageUrl = v) } }, keyboard = KeyboardType.Uri)

        // عملة واحدة لكل مبالغ المنتج؛ تبقى العملة المستوردة ظاهرة حتى لو لم تكن من الثلاث
        DropdownField(
            label = stringResource(R.string.field_currency), valueText = form.currency,
            options = (AppCurrency.entries.map { it.name } + form.currency).distinct(), optionLabel = { it },
            onSelect = { c -> vm.update { it.copy(currency = c) } }, modifier = full
        )
        Field(if (digital) R.string.field_official_price else R.string.field_selling_price, form.selling,
            { v -> vm.update { it.copy(selling = v) } }, error = FormError.SELLING in errors,
            errorText = R.string.err_amount, keyboard = KeyboardType.Decimal)
        if (!digital) {
            Field(R.string.field_supplier_price, form.supplier, { v -> vm.update { it.copy(supplier = v) } },
                error = FormError.SUPPLIER in errors, errorText = R.string.err_amount, keyboard = KeyboardType.Decimal)
            Field(R.string.field_shipping, form.shipping, { v -> vm.update { it.copy(shipping = v) } },
                error = FormError.SHIPPING in errors, errorText = R.string.err_amount, keyboard = KeyboardType.Decimal)
        }
        Field(R.string.field_source_url, form.sourceUrl, { v -> vm.update { it.copy(sourceUrl = v) } }, keyboard = KeyboardType.Uri)

        DropdownField(stringResource(R.string.field_availability), stringResource(form.availability.labelRes),
            Availability.entries, { stringResource(it.labelRes) }, { a -> vm.update { it.copy(availability = a) } }, full)
        DropdownField(stringResource(R.string.field_competition), form.competition?.let { stringResource(it.labelRes) } ?: none,
            listOf<CompetitionLevel?>(null) + CompetitionLevel.entries,
            { c -> c?.let { stringResource(it.labelRes) } ?: none }, { c -> vm.update { it.copy(competition = c) } }, full)
        DropdownField(stringResource(R.string.field_origin), stringResource(form.origin.labelRes),
            DataOrigin.entries, { stringResource(it.labelRes) }, { o -> vm.update { it.copy(origin = o) } }, full)

        if (digital) {
            DropdownField(stringResource(R.string.field_license_type), stringResource(form.licenseType.labelRes),
                LicenseType.entries, { stringResource(it.labelRes) }, { t -> vm.update { it.copy(licenseType = t) } }, full)
            DropdownField(stringResource(R.string.field_commercial_use), stringResource(form.commercialUse.labelRes),
                Permission.entries, { stringResource(it.labelRes) }, { p -> vm.update { it.copy(commercialUse = p) } }, full)
            DropdownField(stringResource(R.string.field_resale), stringResource(form.resale.labelRes),
                Permission.entries, { stringResource(it.labelRes) }, { p -> vm.update { it.copy(resale = p) } }, full)
            Text(stringResource(R.string.license_note), style = MaterialTheme.typography.bodySmall)
            Field(R.string.field_subscription, form.subscription, { v -> vm.update { it.copy(subscription = v) } },
                error = FormError.SUBSCRIPTION in errors, errorText = R.string.err_amount, keyboard = KeyboardType.Decimal)
            Field(R.string.field_renewal, form.renewal, { v -> vm.update { it.copy(renewal = v) } },
                error = FormError.RENEWAL in errors, errorText = R.string.err_amount, keyboard = KeyboardType.Decimal)
            DropdownField(stringResource(R.string.field_billing), stringResource(form.billing.labelRes),
                BillingPeriod.entries, { stringResource(it.labelRes) }, { b -> vm.update { it.copy(billing = b) } }, full)
        }

        Field(R.string.field_notes, form.notes, { v -> vm.update { it.copy(notes = v) } }, singleLine = false)

        Row(full, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
            Button(onClick = { vm.save(onDone) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.save)) }
        }
        if (vm.isEditing) {
            TextButton(onClick = { confirmArchive = true }, modifier = full) {
                Text(stringResource(R.string.archive), color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmArchive) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text(stringResource(R.string.archive_title)) },
            text = { Text(stringResource(R.string.archive_text)) },
            confirmButton = { TextButton(onClick = { confirmArchive = false; vm.archive(onDone) }) { Text(stringResource(R.string.archive)) } },
            dismissButton = { TextButton(onClick = { confirmArchive = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun Field(
    @StringRes label: Int, value: String, onChange: (String) -> Unit,
    error: Boolean = false, @StringRes errorText: Int? = null,
    keyboard: KeyboardType = KeyboardType.Text, singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(stringResource(label)) },
        isError = error,
        supportingText = if (error && errorText != null) ({ Text(stringResource(errorText)) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        singleLine = singleLine, minLines = if (singleLine) 1 else 3,
        modifier = Modifier.fillMaxWidth()
    )
}
