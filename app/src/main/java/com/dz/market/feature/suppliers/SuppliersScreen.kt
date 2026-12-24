package com.dz.market.feature.suppliers

import com.dz.market.domain.util.Bidi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dz.market.R
import com.dz.market.core.database.ProductDao
import com.dz.market.core.database.SupplierDao
import com.dz.market.core.database.entity.*
import com.dz.market.core.designsystem.*
import com.dz.market.data.repository.ExchangeRateRepository
import com.dz.market.domain.calculator.DecimalInput
import com.dz.market.domain.calculator.RateTable
import com.dz.market.domain.model.AppCurrency
import com.dz.market.domain.model.ProductKind
import com.dz.market.domain.model.RateType
import com.dz.market.domain.util.MoneyFormat
import com.dz.market.domain.util.MoneyParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/** عرض مع تكلفته الكاملة بالدينار (شراء + شحن). null: سعر الصرف ناقص، فلا يُرتَّب بالتخمين. */
data class RankedOffer(val offer: SupplierOfferEntity, val supplier: SupplierEntity, val totalDzd: Long?)
data class ProductOffers(val product: ProductEntity, val offers: List<RankedOffer>)

internal fun rankOffers(products: List<ProductEntity>, suppliers: List<SupplierEntity>, offers: List<SupplierOfferEntity>, rates: List<RateTable>): List<ProductOffers> {
    val sup = suppliers.associateBy { it.id }
    fun dzd(minor: Long, c: String) = AppCurrency.fromCode(c)?.let { from -> rates.firstNotNullOfOrNull { it.convert(minor, from, AppCurrency.DZD) } }
    return products.mapNotNull { p ->
        val list = offers.filter { it.productId == p.id }.mapNotNull { o -> sup[o.supplierId]?.let { RankedOffer(o, it, dzd(o.priceMinor + (o.shippingMinor ?: 0), o.currency)) } }
            .sortedWith(compareBy(nullsLast<Long>()) { r: RankedOffer -> r.totalDzd })
        if (list.isEmpty()) null else ProductOffers(p, list)
    }
}

@HiltViewModel
class SuppliersViewModel @Inject constructor(private val dao: SupplierDao, productDao: ProductDao, rates: ExchangeRateRepository) : ViewModel() {
    val suppliers = stateOf(dao.observeAll(), emptyList())
    val products = stateOf(productDao.observeAllActive(), emptyList())
    val comparison = stateOf(combine(productDao.observeAllActive(), dao.observeAll(), dao.observeCurrentOffers(), rates.tables) { p, s, o, t ->
        rankOffers(p, s, o, RateType.entries.mapNotNull { t[it] })
    }, emptyList())
    fun save(s: SupplierEntity) = viewModelScope.launch { dao.upsert(s) }
    fun delete(id: String) = viewModelScope.launch { dao.delete(id) }
    fun addOffer(o: SupplierOfferEntity) = viewModelScope.launch { dao.insertOffer(o) }
}

@Composable
fun SuppliersScreen(vm: SuppliersViewModel = hiltViewModel()) {
    val suppliers by vm.suppliers.collectAsStateWithLifecycle()
    val products by vm.products.collectAsStateWithLifecycle()
    val comparison by vm.comparison.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf<SupplierEntity?>(null) }
    var delete by remember { mutableStateOf<SupplierEntity?>(null) }
    var offerFor by remember { mutableStateOf<SupplierEntity?>(null) }
    val open = rememberOpener()

    Scaffold(floatingActionButton = { if (tab == 0) ExtendedFloatingActionButton(onClick = { edit = SupplierEntity(name = "") }) { Text(stringResource(R.string.sup_add)) } }) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.nav_suppliers)) })
                Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.sup_compare)) })
            }
            if (tab == 0) {
                if (suppliers.isEmpty()) EmptyState(R.string.sup_empty)
                else LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(suppliers, key = { it.id }) { s ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(s.name, style = MaterialTheme.typography.titleMedium)
                                s.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                s.phone?.let { TextButton({ open("tel:$it") }) { Text(it) } }
                                s.email?.let { TextButton({ open("mailto:$it") }) { Text(it) } }
                                s.url?.let { TextButton({ open(it) }) { Text(Bidi.ltr(it), maxLines = 1) } }
                                Row {
                                    TextButton({ offerFor = s }, enabled = products.any { it.kind == ProductKind.PHYSICAL }) { Text(stringResource(R.string.sup_offer)) }
                                    TextButton({ edit = s }) { Text(stringResource(R.string.edit)) }
                                    TextButton({ delete = s }) { Text(stringResource(R.string.calc_delete), color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                }
            } else if (comparison.isEmpty()) EmptyState(R.string.sup_no_offers)
            else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text(stringResource(R.string.sup_compare_note), style = MaterialTheme.typography.bodySmall) }
                items(comparison, key = { it.product.id }) { po ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(Bidi.auto(po.product.name), style = MaterialTheme.typography.titleMedium)
                            po.offers.forEachIndexed { i, r ->
                                InfoRow(r.supplier.name + if (i == 0 && r.totalDzd != null && po.offers.size > 1) " ★" else "", MoneyFormat.format(r.offer.priceMinor, r.offer.currency))
                                Text(
                                    stringResource(R.string.sup_offer_details, r.totalDzd?.let { MoneyFormat.format(it) } ?: stringResource(R.string.no_rate), r.offer.minQuantity),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    edit?.let { s -> SupplierDialog(s, { edit = null }) { vm.save(it); edit = null } }
    delete?.let { s -> ConfirmDialog(stringResource(R.string.sup_delete, s.name), R.string.calc_delete, { delete = null }) { vm.delete(s.id); delete = null } }
    offerFor?.let { s -> OfferDialog(s, products.filter { it.kind == ProductKind.PHYSICAL }, { offerFor = null }) { vm.addOffer(it); offerFor = null } }
}

@Composable
private fun SupplierDialog(s: SupplierEntity, onDismiss: () -> Unit, onSave: (SupplierEntity) -> Unit) {
    var name by remember { mutableStateOf(s.name) }; var phone by remember { mutableStateOf(s.phone.orEmpty()) }
    var email by remember { mutableStateOf(s.email.orEmpty()) }; var url by remember { mutableStateOf(s.url.orEmpty()) }; var notes by remember { mutableStateOf(s.notes.orEmpty()) }
    fun String.orNull() = trim().ifEmpty { null }
    val badUrl = url.isNotBlank() && !url.trim().startsWith("http")
    FormDialog(R.string.sup_form, name.isNotBlank() && !badUrl, onDismiss, { onSave(s.copy(name = name.trim(), phone = phone.orNull(), email = email.orNull(), url = url.orNull(), notes = notes.orNull())) }) {
        TextInput(name, { name = it }, R.string.field_name); TextInput(phone, { phone = it }, R.string.sup_phone, keyboard = KeyboardType.Phone)
        TextInput(email, { email = it }, R.string.sup_email, keyboard = KeyboardType.Email); TextInput(url, { url = it }, R.string.sup_url, keyboard = KeyboardType.Uri, error = badUrl)
        TextInput(notes, { notes = it }, R.string.field_notes)
    }
}

@Composable
private fun OfferDialog(s: SupplierEntity, products: List<ProductEntity>, onDismiss: () -> Unit, onSave: (SupplierOfferEntity) -> Unit) {
    var product by remember { mutableStateOf(products.firstOrNull()) }; var price by remember { mutableStateOf("") }; var ship by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("1") }; var cur by remember { mutableStateOf(AppCurrency.DZD) }
    val p = MoneyParser.toMinor(price)?.takeIf { it > 0 }; val sh = if (ship.isBlank()) 0L else MoneyParser.toMinor(ship); val q = DecimalInput.count(qty)?.takeIf { it > 0 }
    FormDialog(R.string.sup_offer, product != null && p != null && sh != null && q != null, onDismiss, {
        onSave(SupplierOfferEntity(productId = product!!.id, supplierId = s.id, priceMinor = p!!, currency = cur.name, shippingMinor = sh?.takeIf { it > 0 }, minQuantity = q!!))
    }) {
        ProductPicker(products, product) { product = it }
        DropdownField(stringResource(R.string.field_currency), cur.name, AppCurrency.entries, { it.name }, { cur = it }, Modifier.fillMaxWidth())
        TextInput(price, { price = it }, R.string.calc_purchase, keyboard = KeyboardType.Decimal); TextInput(ship, { ship = it }, R.string.sup_ship_unit, keyboard = KeyboardType.Decimal)
        TextInput(qty, { qty = it }, R.string.sup_min_qty, keyboard = KeyboardType.Number)
    }
}
