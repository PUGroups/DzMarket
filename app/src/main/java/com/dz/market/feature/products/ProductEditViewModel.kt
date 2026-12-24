package com.dz.market.feature.products

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dz.market.core.database.*
import com.dz.market.core.database.entity.*
import com.dz.market.data.repository.PriceHistoryRepository
import com.dz.market.domain.model.*
import com.dz.market.domain.util.MoneyFormat
import com.dz.market.domain.util.MoneyParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class FormError { NAME_REQUIRED, SELLING, SUPPLIER, SHIPPING, SUBSCRIPTION, RENEWAL }

data class ProductForm(
    val currency: String = AppCurrency.DZD.name,
    val name: String = "", val categoryKey: String = "", val brand: String = "", val model: String = "",
    val imageUrl: String = "", val selling: String = "", val supplier: String = "", val shipping: String = "",
    val sourceUrl: String = "", val notes: String = "",
    val availability: Availability = Availability.UNKNOWN,
    val competition: CompetitionLevel? = null,
    val origin: DataOrigin = DataOrigin.MANUAL,
    val licenseType: LicenseType = LicenseType.UNKNOWN,
    val commercialUse: Permission = Permission.UNKNOWN,
    val resale: Permission = Permission.UNKNOWN,
    val subscription: String = "", val renewal: String = "",
    val billing: BillingPeriod = BillingPeriod.UNKNOWN, val vendor: String = ""
)

@HiltViewModel
class ProductEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val products: ProductDao,
    private val licenses: LicenseDao,
    private val offers: OfferDao,
    private val prices: PriceHistoryRepository
) : ViewModel() {
    val kind: ProductKind = ProductKind.valueOf(checkNotNull(savedState.get<String>("kind")))
    private val productId: String? = savedState.get<String>("id")
    val isEditing = productId != null
    private var existing: ProductEntity? = null

    private val _form = MutableStateFlow(
        // الحقول المُمرَّرة تأتي من إعلان شاركه المستخدم من تطبيق آخر
        ProductForm(
            categoryKey = Categories.options(kind).first().key, name = savedState.get<String>("name").orEmpty(),
            sourceUrl = savedState.get<String>("url").orEmpty(), selling = savedState.get<String>("price").orEmpty(),
            currency = savedState.get<String>("currency") ?: AppCurrency.DZD.name
        )
    )
    val form: StateFlow<ProductForm> = _form.asStateFlow()
    private val _errors = MutableStateFlow<Set<FormError>>(emptySet())
    val errors: StateFlow<Set<FormError>> = _errors.asStateFlow()

    init { productId?.let { id -> viewModelScope.launch { load(id) } } }

    fun update(transform: (ProductForm) -> ProductForm) { _form.update(transform) }

    private suspend fun load(id: String) {
        val p = products.getById(id) ?: return
        existing = p
        val digital = p.kind == ProductKind.DIGITAL
        val lic = if (digital) licenses.get(id) else null
        val off = if (digital) offers.getPrimary(id) else null
        _form.value = ProductForm(
            currency = p.currency,
            name = p.name, categoryKey = p.categoryKey, brand = p.brand.orEmpty(), model = p.model.orEmpty(),
            imageUrl = p.imageUrl.orEmpty(),
            selling = p.sellingPriceMinor?.let(MoneyFormat::toInput).orEmpty(),
            supplier = p.supplierPriceMinor?.let(MoneyFormat::toInput).orEmpty(),
            shipping = p.shippingMinor?.let(MoneyFormat::toInput).orEmpty(),
            sourceUrl = p.sourceUrl.orEmpty(), notes = p.notes.orEmpty(),
            availability = p.availability, competition = p.competition, origin = p.dataOrigin,
            licenseType = lic?.type ?: LicenseType.UNKNOWN,
            commercialUse = lic?.commercialUse ?: Permission.UNKNOWN,
            resale = lic?.resale ?: Permission.UNKNOWN,
            subscription = off?.subscriptionMinor?.let(MoneyFormat::toInput).orEmpty(),
            renewal = off?.renewalMinor?.let(MoneyFormat::toInput).orEmpty(),
            billing = off?.billing ?: BillingPeriod.UNKNOWN, vendor = off?.vendorName.orEmpty()
        )
    }

    fun save(onDone: () -> Unit) {
        val f = _form.value
        val errs = mutableSetOf<FormError>()
        if (f.name.isBlank()) errs += FormError.NAME_REQUIRED
        fun amount(text: String, err: FormError): Long? {
            if (text.isBlank()) return null
            return MoneyParser.toMinor(text) ?: run { errs += err; null }
        }
        val selling = amount(f.selling, FormError.SELLING)
        val supplier = amount(f.supplier, FormError.SUPPLIER)
        val shipping = amount(f.shipping, FormError.SHIPPING)
        val subscription = amount(f.subscription, FormError.SUBSCRIPTION)
        val renewal = amount(f.renewal, FormError.RENEWAL)
        _errors.value = errs
        if (errs.isNotEmpty()) return

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val old = existing
            val id = old?.id ?: UUID.randomUUID().toString()
            val physical = kind == ProductKind.PHYSICAL
            val product = ProductEntity(
                id = id, kind = kind, name = f.name.trim(), categoryKey = f.categoryKey,
                brand = if (physical) f.brand.trim().ifBlank { null } else null,
                model = if (physical) f.model.trim().ifBlank { null } else null,
                imageUrl = f.imageUrl.trim().ifBlank { null },
                sellingPriceMinor = selling,
                supplierPriceMinor = if (physical) supplier else null,
                shippingMinor = if (physical) shipping else null,
                currency = f.currency,
                competition = f.competition,
                sourceUrl = f.sourceUrl.trim().ifBlank { null },
                availability = f.availability, dataOrigin = f.origin,
                supplierId = old?.supplierId, notes = f.notes.trim().ifBlank { null },
                lastVerifiedAt = if (f.origin == DataOrigin.VERIFIED) now else old?.lastVerifiedAt,
                createdAt = old?.createdAt ?: now, archived = false
            )
            products.upsert(product)
            // سجل جديد في التاريخ فقط عند تغيّر السعر أو عملته؛ لا تعديل لأي سجل قديم.
            if (selling != null && (selling != old?.sellingPriceMinor || f.currency != old.currency))
                prices.record(
                    productId = id, priceMinor = selling, currency = product.currency,
                    originalUrl = product.sourceUrl, availability = f.availability, origin = f.origin, at = now
                )
            if (kind == ProductKind.DIGITAL) {
                licenses.upsert(LicenseEntity(id, f.licenseType, f.commercialUse, f.resale, null))
                offers.upsert(
                    OfferEntity(
                        id = "$id:primary", productId = id, vendorName = f.vendor.trim().ifBlank { null },
                        subscriptionMinor = subscription, renewalMinor = renewal, billing = f.billing,
                        url = product.sourceUrl, updatedAt = now
                    )
                )
            }
            onDone()
        }
    }

    fun archive(onDone: () -> Unit) {
        val id = productId ?: return
        viewModelScope.launch { products.archive(id); onDone() }
    }
}
